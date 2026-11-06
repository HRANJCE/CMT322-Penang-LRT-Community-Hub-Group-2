package com.example.service;
import com.example.exception.CustomException;
import com.example.mapper.CommunityUserMapper;
import com.example.utils.TokenUtils;
import jakarta.annotation.Resource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.regex.Pattern;
@Service
public class CommunityUserService {
    @Resource private CommunityUserMapper users;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private static final Set<String> TYPES = Set.of("RESIDENT", "COMMUTER", "BUSINESS");
    private static final Pattern LOGIN = Pattern.compile("[A-Za-z0-9_]{4,40}");
    public void register(Map<String,Object> input) {
        String username = str(input.get("username"));
        String password = input.get("password") == null ? "" : input.get("password").toString();
        String name = str(input.get("name"));
        String stakeholder = str(input.getOrDefault("stakeholderType","RESIDENT")).toUpperCase(Locale.ROOT);
        String email = str(input.get("email"));
        if (!LOGIN.matcher(username).matches() || password.length()<8 || password.length()>72 || name.isBlank() || name.length()>80 || !TYPES.contains(stakeholder))
            throw new CustomException("400", "Please use a 4-40 character username, password of 8-72 characters and valid name/type");
        if (email.length()>120 || (!email.isBlank() && !email.matches("^[^@ ]+@[^@ ]+\\.[^@ ]+$"))) throw new CustomException("400","Invalid email");
        if(users.findByUsername(username)!=null) throw new CustomException("400","Username already exists");
        Map<String,Object> user = new HashMap<>();
        user.put("username",username);user.put("password",encoder.encode(password));user.put("name",name);user.put("stakeholderType",stakeholder);user.put("email",email.isBlank()?null:email);
        users.create(user);
    }
    public Map<String,Object> login(String username, String password) {
        Map<String,Object> found = users.findByUsername(username);
        if(found==null || !encoder.matches(password, String.valueOf(found.get("password")))) throw new CustomException("401","Incorrect username or password");
        Map<String,Object> account = new LinkedHashMap<>(found);
        account.remove("password");
        account.put("token",TokenUtils.createToken(found.get("id")+"-USER", String.valueOf(found.get("password"))));
        return account;
    }
    public Map<String,Object> findById(int id) {return users.findById(id);}
    public static String str(Object value) {return value == null ? "" : value.toString().trim();}
}
