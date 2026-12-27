package com.example.controller;

import com.example.common.Result;
import com.example.exception.CustomException;
import com.example.mapper.FeedbackMapper;
import com.example.mapper.FeedbackMapMapper;
import com.example.service.Phase5Service;
import com.example.service.PrivateFeedbackTranslationService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;
import java.util.*;

/**
 * Resolve existing records by ID on the server; never accept arbitrary private text from a client.
 */
@RestController
@RequestMapping("/lrt/translation")
public class IndexFeedbackTranslationController {

    @Resource
    private FeedbackMapper feedback;

    @Resource
    private FeedbackMapMapper mapPins;

    @Resource
    private PrivateFeedbackTranslationService privateTranslations;

    private static final Set<String> LANGUAGES = Set.of("en", "zh", "ms");

    private static List<Integer> ids(String raw) {
        if (raw == null || raw.length() > 120) {
            throw new CustomException("400", "Invalid record IDs");
        }
        LinkedHashSet<Integer> values = new LinkedHashSet<>();
        try {
            for (String v : raw.split(",")) {
                int id = Integer.parseInt(v.trim());
                if (id < 1) {
                    throw new NumberFormatException();
                }
                values.add(id);
            }
        } catch (NumberFormatException e) {
            throw new CustomException("400", "Invalid record IDs");
        }
        if (values.isEmpty() || values.size() > 10) {
            throw new CustomException("400", "Select up to 10 records");
        }
        return List.copyOf(values);
    }

    private static void requireAccess(Map<String, Object> record, HttpServletRequest request) {
        if (!Phase5Service.staff(request) && !("USER".equals(Phase5Service.role(request)) &&
                record.get("userId") instanceof Number owner && owner.intValue() == Phase5Service.id(request))) {
            throw new CustomException("403", "Not your feedback");
        }
    }

    // Display is a database-only read; the worker generates translations independently.
    @GetMapping("/feedback")
    public Result cases(@RequestParam String ids, @RequestParam String locale,
            @RequestParam(defaultValue = "false") boolean withHistory, HttpServletRequest req) {
        if (!LANGUAGES.contains(locale)) {
            throw new CustomException("400", "Invalid language");
        }
        Map<String, Object> output = new LinkedHashMap<>();
        for (Integer id : ids(ids)) {
            Map<String, Object> record = feedback.translationSource(id);
            if (record == null || record.isEmpty()) continue;
            requireAccess(record, req);
            output.put(String.valueOf(id), privateTranslations.snapshot(id,record,locale,withHistory));
        }
        return Result.success(output);
    }

    // Compatibility for older callers: this endpoint also only reads saved translations.
    @PostMapping("/feedback")
    public Result translateCase(@RequestBody Map<String, Object> body, HttpServletRequest req) {
        String locale=String.valueOf(body.get("locale"));
        if (!LANGUAGES.contains(locale)) throw new CustomException("400","Invalid language");
        List<Integer> requested=ids(String.valueOf(body.get("id")));
        if (requested.size()!=1) throw new CustomException("400","Select one case for translation");
        int id=requested.get(0);
        Map<String,Object> record=feedback.translationSource(id);
        if (record==null || record.isEmpty()) throw new CustomException("404","Feedback not found");
        requireAccess(record,req);
        return Result.success(privateTranslations.snapshot(id,record,locale,Boolean.TRUE.equals(body.get("withHistory"))));
    }

    // Only public, opted-in and approved pins are retrieved by the mapper.
    @GetMapping("/public-pins")
    public Result pins(@RequestParam String ids, @RequestParam String locale) {
        if (!LANGUAGES.contains(locale)) {
            throw new CustomException("400", "Invalid language");
        }
        Map<String, Map<String, String>> output = new LinkedHashMap<>();
        for (Integer id : ids(ids)) {
            Map<String, Object> row = mapPins.publicPinById(id);
            if (row == null || row.isEmpty()) continue;
            output.put(String.valueOf(id),privateTranslations.publicFields(id,row,locale,List.of("title","location")));
        }
        return Result.success(output);
    }
}
