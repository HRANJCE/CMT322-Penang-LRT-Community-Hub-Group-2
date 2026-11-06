package com.example.controller;
import com.example.common.Result;
import com.example.entity.Account;
import com.example.service.AdminService;
import com.example.service.CommunityUserService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;
import com.example.exception.CustomException;
import com.example.entity.Admin;
import java.util.LinkedHashMap;
import java.util.Map;
@RestController
public class WebController {
 @Resource private AdminService adminService;
 @Resource private CommunityUserService communityUserService;
 @GetMapping("/") public Result hello(){return Result.success("LRT Community Hub API");}
 @PostMapping("/login") public Result login(@RequestBody Account account){
   if("ADMIN".equals(account.getRole())) {
      Admin admin=adminService.login(account);
      Map<String,Object> safe=new LinkedHashMap<>();
      safe.put("id",admin.getId()); safe.put("username",admin.getUsername());safe.put("name",admin.getName());
      safe.put("role",admin.getRole());safe.put("avatar",admin.getAvatar());safe.put("token",admin.getToken());
      return Result.success(safe);
   }
   if("USER".equals(account.getRole())) return Result.success(communityUserService.login(account.getUsername(),account.getPassword()));
   return Result.error("400","Choose an account role");
 }
 @PostMapping("/register") public Result register(@RequestBody Map<String,Object> input){communityUserService.register(input);return Result.success();}
 @PutMapping("/updatePassword") public Result updatePassword(@RequestBody Account account,HttpServletRequest request){
   if("ADMIN".equals(request.getAttribute("authenticatedRole")) && "ADMIN".equals(account.getRole())){
    Admin me=adminService.selectById((int)request.getAttribute("authenticatedId"));
    if(me==null || !me.getUsername().equals(account.getUsername())) throw new CustomException("403","Account mismatch");
    adminService.updatePassword(account);return Result.success();
   }
   return Result.error("403","Unsupported role");
 }
}
