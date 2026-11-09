package com.example.desktop;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@Profile("desktop")
public class DesktopBootstrap implements ApplicationRunner {
    private final JdbcTemplate db;
    public DesktopBootstrap(JdbcTemplate db) { this.db = db; }

    @Override
    public void run(ApplicationArguments args) {
        Integer count = db.queryForObject("SELECT COUNT(*) FROM admin", Integer.class);
        if (count != null && count == 0) {
            String hashed = new BCryptPasswordEncoder().encode("Demo322@ChangeMe");
            db.update("INSERT INTO admin(username,password,name,role) VALUES(?,?,?,?)",
                "admin",hashed,"Administrator","ADMIN");
        }
    }
}
