package com.example.controller;

import com.example.common.Result;
import com.example.mapper.FeedbackMapMapper;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/lrt/map")
public class FeedbackMapController {

    @Resource
    private FeedbackMapMapper mapper;

    @GetMapping("/public")
    public Result listPublicPins() {
        return Result.success(mapper.publicPins());
    }
}
