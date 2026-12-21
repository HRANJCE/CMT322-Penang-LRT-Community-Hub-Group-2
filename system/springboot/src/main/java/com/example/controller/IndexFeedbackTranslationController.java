package com.example.controller;

import com.example.common.Result;
import com.example.exception.CustomException;
import com.example.mapper.FeedbackMapper;
import com.example.mapper.FeedbackMapMapper;
import com.example.service.IndexTranslateService;
import com.example.service.Phase5Service;
import com.example.service.PrivateFeedbackTranslationService;
import com.example.service.TranslationPrivacy;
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
    private IndexTranslateService translator;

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

    private static String sourceLanguage(Object value, String text) {
        String locale = String.valueOf(value == null ? "en" : value).toLowerCase(Locale.ROOT);
        if (text.codePoints().anyMatch(c -> c >= 0x3400 && c <= 0x9FFF)) {
            return "zh";
        }
        return LANGUAGES.contains(locale) ? locale : "en";
    }

    private static void add(Map<String, Map<String, String>> groups, String key, Object raw,
            Object language, String target) {
        String text = raw == null ? "" : String.valueOf(raw).trim();
        String source = sourceLanguage(language, text);
        if (!source.equals(target) && TranslationPrivacy.canTranslatePublicText(text)) {
            groups.computeIfAbsent(source, ignored -> new LinkedHashMap<>()).put(key, text);
        }
    }

    private Map<String, String> translate(Map<String, Map<String, String>> groups, String target,
            boolean privateContent) {
        Map<String, String> result = new LinkedHashMap<>();
        for (var group : groups.entrySet()) {
            result.putAll(privateContent
                    ? translator.translatePrivate(group.getValue(), group.getKey(), target)
                    : translator.translate(group.getValue(), group.getKey(), target));
        }
        return result;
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
        Map<String, Map<String, String>> groups = new LinkedHashMap<>();
        for (Integer id : ids(ids)) {
            Map<String, Object> row = mapPins.publicPinById(id);
            if (row == null || row.isEmpty()) {
                continue;
            }
            output.put(String.valueOf(id), new LinkedHashMap<>());
            for (String field : List.of("title", "location")) {
                add(groups, id + "_" + field, row.get(field), row.get("contentLang"), locale);
            }
        }
        for (var entry : translate(groups, locale, false).entrySet()) {
            String key = entry.getKey();
            int split = key.indexOf('_');
            if (split > 0 && output.containsKey(key.substring(0, split))) {
                output.get(key.substring(0, split)).put(key.substring(split + 1), entry.getValue());
            }
        }
        return Result.success(output);
    }
}
