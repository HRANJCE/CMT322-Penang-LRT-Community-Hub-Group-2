package com.example.service;

import com.example.mapper.FeedbackMapper;
import com.example.mapper.FeedbackTranslationMapper;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * The existing feedback transaction never waits for an external translator.
 * Scans committed records (including imported history), atomically claims bounded jobs,
 * persists only case-scoped results, retries at most three times per source revision.
 */
@Service
public class PrivateFeedbackTranslationService {
    private static final Logger log=LoggerFactory.getLogger(PrivateFeedbackTranslationService.class);
    private static final List<String> FIELDS=List.of("title","location","description","staffReply");
    @Resource private FeedbackTranslationMapper jobs;
    @Resource private FeedbackMapper feedback;
    @Resource private IndexTranslateService translator;
    @Value("${index-translate.feedback-auto-enabled:true}") private boolean enabled=true;
    @Value("${index-translate.enabled:true}") private boolean upstreamEnabled=true;

    private boolean historyFirst=false;
    private boolean databaseWarning=false;

    private record Job(boolean history,int id,int caseId,String field,String raw,String hint,String hash,String target) {
        static Job of(boolean history,Map<String,Object> r) {
            return new Job(history,((Number)r.get("rowId")).intValue(),((Number)r.get("caseId")).intValue(),
                str(r.get("fieldName")),str(r.get("sourceText")),str(r.get("sourceHint")),
                str(r.get("sourceHash")),str(r.get("targetLocale")));
        }
        String source() { return FeedbackTranslationText.source(raw,hint); }
    }
    private record Claimed(Job job,String token,FeedbackTranslationText.Prepared prepared) {}

    // One bounded upstream batch per tick; Spring runs this off the servlet request thread.
    @Scheduled(initialDelayString="2000",fixedDelayString="2000")
    public void process() {
        if (!enabled || !upstreamEnabled) return;
        try {
            jobs.expireFeedback(); jobs.expireHistory();
            List<Job> candidates=new ArrayList<>();
            List<Job> f=jobs.feedbackCandidates().stream().map(r->Job.of(false,r)).toList();
            List<Job> h=jobs.historyCandidates().stream().map(r->Job.of(true,r)).toList();
            if (historyFirst) { candidates.addAll(h); candidates.addAll(f); }
            else { candidates.addAll(f); candidates.addAll(h); }
            historyFirst=!historyFirst;
            databaseWarning=false;
            runBatch(candidates);
        } catch (Exception e) {
            // A missing migration, database outage, or translator failure must never stop feedback submission.
            // No user text or SQL parameter values are placed in these application logs.
            if (!databaseWarning) {
                log.warn("Private feedback translation worker unavailable ({}). Check translation migration/database.",e.getClass().getSimpleName());
                databaseWarning=true;
            }
        }
    }

    private void runBatch(List<Job> candidates) {
        List<Claimed> batch=new ArrayList<>();
        int characters=0;
        for (Job job:candidates) {
            if (FeedbackTranslationText.neutral(job.raw()) || job.source().equals(job.target())) {
                String token=claim(job);
                if (token!=null) finish(job,token,"SAME",null);
                continue;
            }
            FeedbackTranslationText.Prepared prepared=FeedbackTranslationText.prepare(job.raw());
            if (prepared==null) {
                String token=claim(job);
                if (token!=null) finish(job,token,"SKIPPED",null);
                continue;
            }
            String prior=jobs.sameCaseResult(job.caseId(),job.hash(),job.target());
            if (prior!=null && !prior.isBlank()) {
                String token=claim(job);
                if(token!=null) finish(job,token,"READY",prior);
                continue;
            }
            // Never mix the contents of unrelated private cases in one upstream request.
            if (!batch.isEmpty()) {
                Job first=batch.get(0).job();
                if (first.caseId()!=job.caseId() || !first.source().equals(job.source()) ||
                    !first.target().equals(job.target()) || batch.size()>=8 ||
                    characters+prepared.screened().length()>4500) continue;
            }
            String token=claim(job);
            if (token==null) continue;
            characters+=prepared.screened().length();
            batch.add(new Claimed(job,token,prepared));
        }
        if (batch.isEmpty()) return;
        Map<String,String> inputs=new LinkedHashMap<>();
        Map<String,String> aliases=new HashMap<>();
        Map<Claimed,String> keys=new LinkedHashMap<>();
        for (Claimed task:batch) {
            String key=aliases.computeIfAbsent(task.job().hash(),ignored->"text"+(aliases.size()+1));
            inputs.putIfAbsent(key,task.prepared().screened());
            keys.put(task,key);
        }
        Job first=batch.get(0).job();
        Map<String,String> translated;
        try {
            translated=translator.translatePrivate(inputs,first.source(),first.target());
            if(translated==null) translated=Map.of();
        } catch (Exception e) {
            translated=Map.of();
            log.warn("Private feedback translation request failed ({})",e.getClass().getSimpleName());
        }
        for (Claimed task:batch) {
            String restored=task.prepared().restore(translated.get(keys.get(task)));
            if (restored!=null && restored.length()<=20000) finish(task.job(),task.token(),"READY",restored);
            else finish(task.job(),task.token(),"RETRY",null);
        }
    }

    private String claim(Job j) {
        String token=UUID.randomUUID().toString();
        int changed;
        if(j.history()) {
            jobs.insertHistory(j.id(),j.target(),j.hash());
            changed=jobs.claimHistory(j.id(),j.target(),j.hash(),token);
        } else {
            jobs.insertFeedback(j.id(),j.field(),j.target(),j.hash());
            changed=jobs.claimFeedback(j.id(),j.field(),j.target(),j.hash(),token);
        }
        return changed==1?token:null;
    }
    private void finish(Job j,String token,String status,String text) {
        if(j.history()) jobs.finishHistory(j.id(),j.target(),j.hash(),token,status,text);
        else jobs.finishFeedback(j.id(),j.field(),j.target(),j.hash(),token,status,text);
    }

    /**
     * Auth is checked by the controller before calling this method. Read only: never calls
     * the translator, never exposes a stale result, never reads another case's history.
     */
    public Map<String,Object> snapshot(int id,Map<String,Object> record,String locale,boolean withHistory) {
        Map<String,Object> fields=new LinkedHashMap<>();
        Map<String,Object> history=new LinkedHashMap<>();
        Map<String,Object> fieldStates=new LinkedHashMap<>();
        Map<String,Object> historyStates=new LinkedHashMap<>();
        Map<String,Object> fieldOriginals=new LinkedHashMap<>();
        Map<String,Object> historyOriginals=new LinkedHashMap<>();
        Map<String,Map<String,Object>> byField=index(jobs.feedbackResults(id,locale),"fieldName");
        for(String field:FIELDS) {
            String raw=str(record.get(field));
            if(raw.isBlank()) continue;
            String hint=hint(record.get("staffReply".equals(field)?"replyLang":"contentLang"));
            append(field,raw,hint,locale,byField.get(field),fields,fieldStates,fieldOriginals);
        }
        if(withHistory) {
            Map<String,Map<String,Object>> byHistory=index(jobs.historyResults(id,locale),"historyId");
            for(Map<String,Object> item:feedback.history(id)) {
                if(!FeedbackTranslationText.replyHistory(item)) continue;
                String key=str(item.get("id")),raw=str(item.get("note"));
                if(raw.isBlank()) continue;
                append(key,raw,hint(item.get("noteLang")),locale,byHistory.get(key),history,historyStates,historyOriginals);
            }
        }
        return Map.of("fields",fields,"history",history,"fieldStates",fieldStates,"historyStates",historyStates,
            "fieldOriginals",fieldOriginals,"historyOriginals",historyOriginals);
    }
    private void append(String key,String raw,String hint,String locale,Map<String,Object> stored,
            Map<String,Object> texts,Map<String,Object> states,Map<String,Object> originals) {
        originals.put(key,raw);
        if(FeedbackTranslationText.neutral(raw) || FeedbackTranslationText.source(raw,hint).equals(locale)) {
            states.put(key,"SAME"); return;
        }
        if(stored!=null && FeedbackTranslationText.hash(raw,hint).equals(stored.get("sourceHash"))) {
            String status=str(stored.get("status"));
            String text=str(stored.get("translatedText"));
            if("READY".equals(status) && !text.isBlank()) {
                // Invariant names and untranslatable tokens need no duplicate line.
                if(raw.trim().equals(text.trim())) states.put(key,"SAME");
                else { texts.put(key,text); states.put(key,"READY"); }
                return;
            }
            if(Set.of("PENDING","RUNNING","RETRY","SKIPPED","FAILED","SAME").contains(status)) {
                states.put(key,(enabled && upstreamEnabled)?status:"SKIPPED"); return;
            }
        }
        states.put(key,(enabled && upstreamEnabled)?"PENDING":"SKIPPED");
    }
    private static Map<String,Map<String,Object>> index(List<Map<String,Object>> values,String key) {
        Map<String,Map<String,Object>> result=new HashMap<>();
        if(values!=null) for(var row:values) result.put(str(row.get(key)),row);
        return result;
    }
    private static String str(Object value) { return Objects.toString(value,""); }
    private static String hint(Object value) { return Objects.toString(value,"en"); }
}
