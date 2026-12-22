package com.example.controller;

import com.example.common.Result;
import com.example.service.EventTranslationService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/lrt/events/public")
public class EventTranslationController {
    @Resource private EventTranslationService translations;

    @GetMapping("/translations")
    public Result translations(@RequestParam("eventIds") List<Integer> eventIds,
                               @RequestParam("locale") String locale, HttpServletResponse response) {
        response.setHeader("Cache-Control","no-store");
        return Result.success(translations.snapshot(eventIds,locale));
    }
}
