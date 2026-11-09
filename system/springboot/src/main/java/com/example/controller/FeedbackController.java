package com.example.controller;
import com.example.common.Result;
import com.example.exception.CustomException;
import com.example.mapper.ConstructionMapper;
import com.example.mapper.FeedbackMapper;
import com.example.mapper.FeedbackLocaleMapper;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import java.math.BigDecimal;
@RestController
@RequestMapping("/lrt/feedback")
public class FeedbackController {
 @Resource private FeedbackMapper mapper;
 @Resource private FeedbackLocaleMapper localeMapper;
 @Resource private com.example.mapper.FeedbackMapMapper mapMapper;
 private String lang(HttpServletRequest req){String v=req.getHeader("X-Language");if(v==null)return "en";v=v.toLowerCase(Locale.ROOT);return v.startsWith("zh")?"zh":v.startsWith("ms")?"ms":"en";}
 @Resource private ConstructionMapper construction;
 private static final Set<String> CATEGORIES=Set.of("ROAD_ACCESS","PEDESTRIAN","NOISE","BUSINESS_ACCESS","SAFETY","OTHER");
 private static final Set<String> STATUSES=Set.of("SUBMITTED","UNDER_REVIEW","IN_PROGRESS","RESOLVED","CLOSED");
 @PostMapping("/submit") @Transactional public Result submit(@RequestBody Map<String,Object> input,HttpServletRequest request) {
  if(!"USER".equals(request.getAttribute("authenticatedRole"))) throw new CustomException("403","Please use a community account");
  String title = str(input.get("title")),desc=str(input.get("description")),location=str(input.get("location")),category=str(input.get("category"));
  if(title.isBlank()||desc.isBlank()||location.isBlank()||title.length()>160||location.length()>180||desc.length()>5000||!CATEGORIES.contains(category)) throw new CustomException("400","Please complete valid feedback details");
  Integer constructionId = null;
  if(input.get("constructionId") != null && !str(input.get("constructionId")).isBlank()) {
   try{constructionId=Integer.valueOf(str(input.get("constructionId")));}catch(NumberFormatException e){throw new CustomException("400","Invalid construction ID");}
   if(construction.byId(constructionId)==null) throw new CustomException("400","Construction item not found");
  }
  Map<String,Object> row=new HashMap<>(); row.put("title",title);row.put("description",desc);row.put("location",location);row.put("category",category);
  row.put("constructionId",constructionId);row.put("userId",request.getAttribute("authenticatedId"));
  mapper.create(row);
  int id=((Number)row.get("id")).intValue();
  Object rawLat = input.get("latitude"), rawLng = input.get("longitude");
  if (rawLat != null || rawLng != null) {
   if (rawLat == null || rawLng == null) throw new CustomException("400","Both coordinates are required");
   try {
    BigDecimal lat = new BigDecimal(String.valueOf(rawLat));
    BigDecimal lng = new BigDecimal(String.valueOf(rawLng));
    if (lat.compareTo(BigDecimal.valueOf(-90)) < 0 || lat.compareTo(BigDecimal.valueOf(90)) > 0 ||
        lng.compareTo(BigDecimal.valueOf(-180)) < 0 || lng.compareTo(BigDecimal.valueOf(180)) > 0)
       throw new CustomException("400","Invalid coordinates");
    boolean publish = Boolean.TRUE.equals(input.get("showOnMap"));
    mapMapper.create(id,lat,lng,publish);
   } catch (NumberFormatException e) { throw new CustomException("400","Invalid coordinates"); }
  } else if (Boolean.TRUE.equals(input.get("showOnMap"))) throw new CustomException("400","Select a map location before publishing");
  localeMapper.author(id,lang(request));localeMapper.history(addHistory(id,null,"SUBMITTED","Feedback received","USER"),"en");
  return Result.success(Map.of("id",id));
 }
 @GetMapping("/mine") public Result mine(HttpServletRequest req) {
  if(!"USER".equals(req.getAttribute("authenticatedRole"))) throw new CustomException("403","Community account required");
  return Result.success(mapper.mine((int)req.getAttribute("authenticatedId")));
 }
 @GetMapping("/admin/list") public Result all(){return Result.success(mapper.adminList());}
 @GetMapping("/history/{id}") public Result history(@PathVariable int id,HttpServletRequest req) {
  Map<String,Object> found=mapper.byId(id);
  if(found==null) throw new CustomException("404","Feedback not found");
  if(!"ADMIN".equals(req.getAttribute("authenticatedRole")) && (!"USER".equals(req.getAttribute("authenticatedRole")) || ((Number)found.get("userId")).intValue() != (int)req.getAttribute("authenticatedId"))) throw new CustomException("403","Not your feedback");
  return Result.success(mapper.history(id));
 }
 @PutMapping("/admin/status/{id}") @Transactional public Result status(@PathVariable int id,@RequestBody Map<String,Object> body,HttpServletRequest req) {
  Map<String,Object> old=mapper.byId(id);if(old==null)throw new CustomException("404","Feedback not found");
  String status=str(body.get("status")),reply=str(body.get("reply"));
  if(!STATUSES.contains(status) || reply.length()>5000 || (reply.isBlank() && !status.equals("SUBMITTED"))) throw new CustomException("400","Select status and provide a response");
  mapper.changeStatus(id,status,reply);localeMapper.reply(id,lang(req));localeMapper.history(addHistory(id,String.valueOf(old.get("status")),status,reply,"ADMIN"),lang(req));return Result.success();
 }
 @GetMapping("/admin/stats") public Result stats(){return Result.success(Map.of("totalFeedback",mapper.total(),"pendingFeedback",mapper.pending()));}
 private int addHistory(int feedbackId,String oldStatus,String newStatus,String note,String operatorRole){
  Map<String,Object> data=new HashMap<>();
  data.put("feedbackId",feedbackId);data.put("oldStatus",oldStatus);data.put("newStatus",newStatus);
  data.put("note",note);data.put("operatorRole",operatorRole);
  mapper.log(data);
  return ((Number)data.get("id")).intValue();
 }
 private static String str(Object val){return val==null?"":val.toString().trim();}
}
