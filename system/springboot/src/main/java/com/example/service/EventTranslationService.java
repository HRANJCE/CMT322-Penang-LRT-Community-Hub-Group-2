package com.example.service;

import com.example.mapper.EventTranslationMapper;
import com.example.exception.CustomException;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.concurrent.*;

/** Asynchronous event-only translations. Read requests never invoke the external API. */
@Service
public class EventTranslationService {
    private static final Logger log = LoggerFactory.getLogger(EventTranslationService.class);
    private static final Set<String> FIELDS = Set.of("title","venue","description");
    private static final Set<String> LOCALES = Set.of("zh","en","ms");
    @Resource private EventTranslationMapper mapper;
    @Resource private IndexTranslateService translator;
    @Value("${index-translate.enabled:true}") private boolean upstreamEnabled = true;
    @Value("${index-translate.event-auto-enabled:true}") private boolean enabled = true;
    private ScheduledExecutorService executor;
    private boolean warned;

    // Independent scheduler: a slow event translation does not hold up the existing feedback scheduler.
    @PostConstruct
    void start() {
        if (!enabled || !upstreamEnabled) return;
        executor = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task,"lrt-event-translation"); thread.setDaemon(true); return thread;
        });
        executor.scheduleWithFixedDelay(this::process,2,2,TimeUnit.SECONDS);
    }
    @PreDestroy
    void stop() { if (executor != null) executor.shutdownNow(); }

    record Job(int id,String field,String raw,String hash,String locale) {
        static Job of(Map<String,Object> r) {
            return new Job(((Number)r.get("eventId")).intValue(),str(r.get("fieldName")),
                    str(r.get("sourceText")),str(r.get("sourceHash")),str(r.get("targetLocale")));
        }
    }
    record Claimed(Job job,String token,FeedbackTranslationText.Prepared prepared) {}

    public void process() {
        if (!enabled || !upstreamEnabled) return;
        try {
            mapper.expire();
            var jobs = mapper.candidates().stream().map(Job::of).toList();
            warned = false;
            runBatch(jobs);
        } catch (Exception ex) {
            if (!warned) {
                log.warn("Event translation worker unavailable ({}). Check event translation migration/database.",ex.getClass().getSimpleName());
                warned = true;
            }
        }
    }

    private void runBatch(List<Job> jobs) {
        List<Claimed> batch = new ArrayList<>();
        String target = null;
        int characters = 0;
        for (Job job : jobs) {
            if (!FIELDS.contains(job.field()) || !LOCALES.contains(job.locale())) continue;
            if (FeedbackTranslationText.neutral(job.raw())) {
                String token = claim(job);
                if (token != null) finish(job,token,"SAME",null);
                continue;
            }
            // Numeric spans, public contact values and URLs are restored verbatim; credential labels still fail closed.
            var prepared = FeedbackTranslationText.prepare(job.raw());
            if (prepared == null) {
                String token = claim(job);
                if (token != null) finish(job,token,"SKIPPED",null);
                continue;
            }
            if (target != null && (!target.equals(job.locale()) || batch.size()>=8
                    || characters+prepared.screened().length()>4000)) continue;
            String token = claim(job);
            if (token == null) continue;
            target = job.locale();
            characters += prepared.screened().length();
            batch.add(new Claimed(job,token,prepared));
        }
        if (batch.isEmpty()) return;
        Map<String,String> inputs = new LinkedHashMap<>();
        Map<String,String> aliases = new HashMap<>();
        Map<Claimed,String> keys = new LinkedHashMap<>();
        for (Claimed task : batch) {
            String key = aliases.computeIfAbsent(task.job().hash(),ignored -> "text"+(aliases.size()+1));
            inputs.putIfAbsent(key,task.prepared().screened());
            keys.put(task,key);
        }
        Map<String,String> result;
        try { result = translator.translateEvent(inputs,target); }
        catch (Exception ex) { result = Map.of(); }
        if (result == null) result = Map.of();
        for (Claimed task : batch) {
            String text = task.prepared().restore(result.get(keys.get(task)));
            if (text == null || text.length()>20000) finish(task.job(),task.token(),"RETRY",null);
            else if (text.equals(task.job().raw())) finish(task.job(),task.token(),"SAME",null);
            else finish(task.job(),task.token(),"READY",text);
        }
    }

    private String claim(Job j) {
        String token=UUID.randomUUID().toString();
        mapper.insert(j.id(),j.field(),j.locale(),j.hash());
        return mapper.claim(j.id(),j.field(),j.locale(),j.hash(),token)==1?token:null;
    }
    private void finish(Job j,String token,String status,String text) {
        mapper.finish(j.id(),j.field(),j.locale(),j.hash(),token,status,text);
    }

    public Map<String,Map<String,Object>> snapshot(List<Integer> ids,String locale) {
        if (locale == null || !LOCALES.contains(locale) || ids == null || ids.isEmpty() || ids.size()>20
                || ids.stream().anyMatch(id -> id==null || id<=0))
            throw new CustomException("400","Unsupported translation request");
        Map<String,Map<String,Object>> result = new LinkedHashMap<>();
        // The SQL joins only the current source revision and published records.
        for (Map<String,Object> row : mapper.results(ids.stream().distinct().toList(),locale)) {
            String id = str(row.get("eventId")), field = str(row.get("fieldName")), raw = str(row.get("sourceText"));
            if (!FIELDS.contains(field)) continue;
            String state = str(row.get("status")), text = str(row.get("translatedText"));
            if (FeedbackTranslationText.neutral(raw)) state="SAME";
            else if ("READY".equals(state) && !text.isBlank()) state="READY";
            else if ("SAME".equals(state) || "SKIPPED".equals(state) || "FAILED".equals(state)) { /* terminal */ }
            else state=enabled && upstreamEnabled?"PENDING":"SKIPPED";
            Map<String,Object> value = new LinkedHashMap<>();
            value.put("original",raw); value.put("state",state);
            if ("READY".equals(state)) value.put("text",text);
            result.computeIfAbsent(id,ignored -> new LinkedHashMap<>()).put(field,value);
        }
        return result;
    }
    private static String str(Object value) { return Objects.toString(value,""); }
}
