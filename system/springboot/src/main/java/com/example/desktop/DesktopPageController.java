package com.example.desktop;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class DesktopPageController {
    @GetMapping({"/front/**","/manager/**","/login","/register","/404"})
    public String page() {
        return "forward:/index.html";
    }
}
