package com.example.desktop;
import com.example.common.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@RestController
@Profile("desktop")
public class DesktopShutdownController {
    @Autowired private ConfigurableApplicationContext context;

    @PostMapping("/desktop/shutdown")
    public Result shutdown(@RequestHeader(value="X-Desktop-Token",required=false) String supplied) {
        String secret=System.getenv("LRT_DESKTOP_TOKEN");
        if(secret==null || secret.isEmpty() || supplied==null ||
           !MessageDigest.isEqual(secret.getBytes(StandardCharsets.UTF_8),supplied.getBytes(StandardCharsets.UTF_8)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        Thread thread=new Thread(() -> {
            try { Thread.sleep(250); } catch (InterruptedException ignored) {Thread.currentThread().interrupt();}
            int code=SpringApplication.exit(context, () -> 0);
            System.exit(code);
        },"desktop-shutdown");
        thread.setDaemon(false);
        thread.start();
        return Result.success();
    }
}
