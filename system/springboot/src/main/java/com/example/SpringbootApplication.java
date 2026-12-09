package com.example;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.example.mapper")
public class SpringbootApplication {

    public static void main(String[] args) {
        System.err.println("========== 开始启动项目 ==========");

        try {
            SpringApplication.run(SpringbootApplication.class, args);
            System.err.println("========== 启动方法执行完成 ==========");
        } catch (Throwable e) {
            System.err.println("========== 项目启动失败 ==========");
            e.printStackTrace(System.err);
            throw e;
        }
    }
}