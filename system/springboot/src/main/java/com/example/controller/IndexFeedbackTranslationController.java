package com.example.controller;

import com.example.common.Result;
import com.example.exception.CustomException;
import com.example.mapper.FeedbackMapper;
import com.example.mapper.FeedbackMapMapper;
import com.example.service.Phase5Service;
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

    // Keep existing clients compatible without sending feedback to an external provider.
    @GetMapping("/feedback")
    public Result cases(@RequestParam String ids, @RequestParam String locale,
            @RequestParam(defaultValue = "false") boolean withHistory, HttpServletRequest req) {
        if (!LANGUAGES.contains(locale)) {
            throw new CustomException("400", "Invalid language");
        }
        Map<String, Object> output = new LinkedHashMap<>();
        for (Integer id : ids(ids)) {
            Map<String, Object> record = feedback.translationSource(id);
            if (record == null) {
                continue;
            }
            if (!Phase5Service.staff(req) && !("USER".equals(Phase5Service.role(req)) &&
                    ((Number) record.get("userId")).intValue() == Phase5Service.id(req))) {
                throw new CustomException("403", "Not your feedback");
            }
            output.put(String.valueOf(id), Map.of("fields", Map.of(), "history", Map.of(),
                    "privacyProtected", true));
        }
        return Result.success(output);
    }

    @GetMapping("/public-pins")
    public Result pins(@RequestParam String ids, @RequestParam String locale) {
        if (!LANGUAGES.contains(locale)) {
            throw new CustomException("400", "Invalid language");
        }
        Map<String, Map<String, String>> output = new LinkedHashMap<>();
        for (Integer id : ids(ids)) {
            if (mapPins.publicPinById(id) != null) {
                output.put(String.valueOf(id), Map.of());
            }
        }
        return Result.success(output);
    }
}
