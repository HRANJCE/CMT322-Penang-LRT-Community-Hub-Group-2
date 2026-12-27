package com.example.service;

import com.example.mapper.OfficialTranslationMapper;
import jakarta.annotation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Precomputes all supported languages at commit time; no request/page initiates translation. */
@Service
public class OfficialTranslationService {
    private static final Logger log=LoggerFactory.getLogger(OfficialTranslationService.class);
    @Resource private OfficialTranslationMapper mapper;
    @Resource private IndexTranslateService translator;
    @Resource private OfficialTranslationPersistence persistence;
    @Value("${index-translate.enabled:true}") private boolean enabled=true;
    private CommitTranslationQueue<RecordKey> queue;
    private int offset;
    private boolean warned;
    private record RecordKey(String type,int id) {}
    private record Job(String type,int id,String field,String raw,String locale) {
        static Job of(Map<String,Object> r) {
            return new Job((String)r.get("resourceType"),((Number)r.get("resourceId")).intValue(),
                (String)r.get("fieldName"),(String)r.get("sourceText"),(String)r.get("targetLocale"));
        }
        String key() { return type+":"+id+":"+field+":"+locale+":"+FeedbackTranslationText.hash(raw,""); }
    }
    private record Delay(int attempts,long until) {}
    // Only the worker accesses this bounded map; missing rows in the DB remain a durable backlog.
    private final Map<String,Delay> delays=new LinkedHashMap<>(64,0.75f,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String,Delay> eldest) { return size()>4096; }
    };
    @PostConstruct void start() {
        if(enabled) queue=new CommitTranslationQueue<>("lrt-official-translation",this::processSaved,this::recover);
    }
    @PreDestroy void stop() { if(queue!=null) queue.close(); }
    public void saved(String type,int id) { if(queue!=null) queue.afterCommit(new RecordKey(type,id)); }

    private void processSaved(RecordKey key) {
        try { process(mapper.forRecord(key.type(),key.id()),true); }
        catch(Exception e) { log.warn("Saved official translation deferred ({})",e.getClass().getSimpleName()); }
    }
    void recover() {
        try {
            var rows=mapper.missing(offset);
            warned=false;
            if(rows.isEmpty()) { offset=0; return; }
            boolean changed=process(rows,false);
            offset=changed?0:offset+rows.size();
            if(rows.size()<120) offset=0;
        } catch(Exception e) {
            if(!warned) log.warn("Official translation scan failed ({})",e.getClass().getSimpleName());
            warned=true;
        }
    }
    boolean process(List<Map<String,Object>> rows,boolean urgent) {
        Map<String,List<Job>> groups=new LinkedHashMap<>();
        long now=System.currentTimeMillis();
        boolean changed=false;
        for(var row:rows) {
            Job job=Job.of(row);
            Delay delay=delays.get(job.key());
            if(delay!=null && delay.until()>now) continue;
            if(FeedbackTranslationText.neutral(job.raw())) {
                changed|=store(job,job.raw()); continue;
            }
            if(FeedbackTranslationText.prepare(job.raw())==null) {
                // Sensitive or oversized values remain original; never send them to the upstream.
                delays.put(job.key(),new Delay(1,now+3600000)); continue;
            }
            groups.computeIfAbsent(job.type()+":"+job.id()+":"+job.locale(),k->new ArrayList<>()).add(job);
        }
        for(var group:groups.values()) {
            for(int from=0;from<group.size();) {
                int to=from+1, chars=group.get(from).raw().length();
                while(to<group.size() && chars+group.get(to).raw().length()<=3500) chars+=group.get(to++).raw().length();
                changed|=translate(group.subList(from,to)); from=to;
            }
            if(!urgent) break; // bounded recovery; fresh commits get priority.
        }
        return changed;
    }
    private boolean translate(List<Job> group) {
        Map<String,String> input=new LinkedHashMap<>();
        Map<String,FeedbackTranslationText.Prepared> prepared=new LinkedHashMap<>();
        for(int i=0;i<group.size();i++) {
            var p=FeedbackTranslationText.prepare(group.get(i).raw());
            String key="text"+(i+1); input.put(key,p.screened()); prepared.put(key,p);
        }
        Map<String,String> result=translator.translateEvent(input,group.get(0).locale());
        boolean changed=false;
        for(int i=0;i<group.size();i++) {
            Job job=group.get(i); String key="text"+(i+1);
            String translated=prepared.get(key).restore(result==null?null:result.get(key));
            if(translated!=null && translated.getBytes(StandardCharsets.UTF_8).length<=65535) {
                changed|=store(job,translated); delays.remove(job.key());
            } else {
                Delay prior=delays.get(job.key());
                int attempts=prior==null?1:Math.min(10,prior.attempts()+1);
                delays.put(job.key(),new Delay(attempts,System.currentTimeMillis()+Math.min(300000,10000L<<(attempts-1))));
            }
        }
        return changed;
    }
    private boolean store(Job job,String text) {
        return persistence.save(job.type(),job.id(),job.field(),job.locale(),job.raw(),text);
    }
}
