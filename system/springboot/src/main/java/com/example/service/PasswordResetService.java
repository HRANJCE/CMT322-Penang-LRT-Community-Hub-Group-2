package com.example.service;
import com.example.exception.CustomException;
import com.example.mapper.CommunityUserMapper;
import com.example.mapper.Phase5Mapper;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;

@Service
public class PasswordResetService {
 @Resource private CommunityUserMapper users;
 @Resource private Phase5Mapper mapper;
 @Resource private CommunityUserService communityUserService;
 @Resource private ObjectProvider<JavaMailSender> sender;
 @Value("${app.frontend-url:http://localhost:5173}") private String frontend;
 @Value("${spring.mail.username:}") private String from;
 private final SecureRandom random=new SecureRandom();
 private String hash(String value){try{byte[] bytes=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));return HexFormat.of().formatHex(bytes);}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
 @Transactional public void request(Map<String,Object> body){
  String username=CommunityUserService.str(body.get("username"));
  String email=CommunityUserService.str(body.get("email"));
  if(username.isBlank() || email.isBlank())return;
  Map<String,Object> me=users.findByUsername(username);
  if(me==null || me.get("email")==null || !email.equalsIgnoreCase(String.valueOf(me.get("email"))))return;
  int id=((Number)me.get("id")).intValue();
  if(mapper.recentResets(id)>0)return;
  JavaMailSender mail=sender.getIfAvailable();
  if(mail==null || from.isBlank())return; // No insecure token disclosure when mail is unconfigured.
  byte[] raw=new byte[32];random.nextBytes(raw);String token=Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
  mapper.revokeResets(id);mapper.storeReset(id,hash(token));
  SimpleMailMessage message=new SimpleMailMessage();message.setFrom(from);message.setTo(email);message.setSubject("LRT Community Hub password reset");
  message.setText("Reset your password within 15 minutes:\n"+frontend+"/reset-password?token="+token+"\nIf this was not you, ignore this message.");
  try{mail.send(message);}catch(org.springframework.mail.MailException ex){mapper.revokeResets(id);}
 }
 @Transactional public void confirm(Map<String,Object> body){
  String token=CommunityUserService.str(body.get("token"));
  String password=body.get("newPassword")==null?"":String.valueOf(body.get("newPassword"));
  if(!token.matches("[A-Za-z0-9_-]{40,100}"))throw new CustomException("400","Invalid reset link");
  Map<String,Object> row=mapper.validReset(hash(token));
  if(row==null)throw new CustomException("400","Invalid or expired reset link");
  communityUserService.resetPassword(((Number)row.get("userId")).intValue(),password);
  if(mapper.consumeReset(((Number)row.get("id")).longValue())!=1)throw new CustomException("400","Reset link already used");
  int userId=((Number)row.get("userId")).intValue();
  mapper.revokeResets(userId);
  mapper.audit("USER",userId,"PASSWORD_RESET","community_user",userId,null,null);
 }
}
