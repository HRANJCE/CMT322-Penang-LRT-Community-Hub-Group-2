package com.example.service;

import com.example.mapper.*;
import org.apache.ibatis.session.Configuration;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.*;
import java.util.concurrent.*;
import java.lang.reflect.*;

public class TranslationCommitSmokeTest {
 static void check(boolean ok,String msg) { if(!ok)throw new AssertionError(msg); System.out.println("PASS "+msg); }
 static void inject(Object object,String name,Object value)throws Exception { Field f=object.getClass().getDeclaredField(name);f.setAccessible(true);f.set(object,value); }
 @org.junit.jupiter.api.Test
 void commitWakeupAndStoreAllLocales()throws Exception {
  CountDownLatch latch=new CountDownLatch(1);
  List<Integer> processed=new CopyOnWriteArrayList<>();
  try(var queue=new CommitTranslationQueue<Integer>("smoke",id->{processed.add(id);latch.countDown();},()->{})){
    TransactionSynchronizationManager.initSynchronization();
    TransactionSynchronizationManager.setActualTransactionActive(true);
    queue.afterCommit(1);
    Thread.sleep(150);
    check(processed.isEmpty(),"no work before commit");
    for(var sync:TransactionSynchronizationManager.getSynchronizations())sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
    TransactionSynchronizationManager.clearSynchronization();
    TransactionSynchronizationManager.initSynchronization();
    queue.afterCommit(2);
    for(var sync:TransactionSynchronizationManager.getSynchronizations())sync.afterCommit();
    TransactionSynchronizationManager.clearSynchronization();
    TransactionSynchronizationManager.setActualTransactionActive(false);
    check(latch.await(2,TimeUnit.SECONDS)&&processed.equals(List.of(2)),"after-commit immediate wakeup; rollback discarded");
  }
  Configuration cfg=new Configuration();
  cfg.addMapper(OfficialTranslationMapper.class);cfg.addMapper(FeedbackTranslationMapper.class);cfg.addMapper(EventTranslationMapper.class);
  for(var item:List.of(Map.entry(OfficialTranslationMapper.class,"forRecord"),Map.entry(FeedbackTranslationMapper.class,"feedbackCandidatesFor"),Map.entry(FeedbackTranslationMapper.class,"historyCandidatesFor"),Map.entry(EventTranslationMapper.class,"candidatesFor"))){
    String sql=cfg.getMappedStatement(item.getKey().getName()+"."+item.getValue()).getBoundSql(Map.of("id",6,"type","notice")).getSql();
    check(sql.contains("=?"),"mapper bound query "+item.getValue());
  }
  var official=new OfficialTranslationService();
  List<String> calls=new ArrayList<>(),saved=new ArrayList<>();
  IndexTranslateService translator=new IndexTranslateService(){
    @Override public Map<String,String> translateEvent(Map<String,String> fields,String target){
      calls.add(target);
      check(fields.values().stream().noneMatch(t->t.contains("12345678")),"masked original in "+target+" request");
      Map<String,String> translated=new LinkedHashMap<>();
      fields.forEach((k,v)->translated.put(k,target+":"+v));return translated;
    }
  };
  OfficialTranslationPersistence persistence=new OfficialTranslationPersistence(){
    @Override public boolean save(String type,int id,String field,String locale,String raw,String text){
      saved.add(locale+" "+text);return true;
    }
  };
  inject(official,"translator",translator);inject(official,"persistence",persistence);
  List<Map<String,Object>> rows=new ArrayList<>();
  for(String locale:List.of("en","zh","ms"))rows.add(Map.of("resourceType","notice","resourceId",1,"fieldName","title","sourceText","施工活动12345678","targetLocale",locale));
  check(official.process(rows,true),"successful translation batch");
  check(calls.size()==3 && saved.size()==3 && saved.stream().allMatch(x->x.contains("12345678")),"all 3 locales persisted; protected values restored");
  calls.clear();saved.clear();
  official.process(List.of(Map.of("resourceType","notice","resourceId",2,"fieldName","content","sourceText","password secret","targetLocale","zh")),true);
  check(calls.isEmpty() && saved.isEmpty(),"credential-like content never sent upstream");
 }
}
