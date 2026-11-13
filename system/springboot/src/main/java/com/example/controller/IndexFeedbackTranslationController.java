package com.example.controller;

import com.example.common.Result;
import com.example.exception.CustomException;
import com.example.mapper.FeedbackMapper;
import com.example.mapper.FeedbackMapMapper;
import com.example.service.IndexTranslateService;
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

    @Resource
    private IndexTranslateService translator;
    private static final Set<String> LANGUAGES = Set.of("en", "zh", "ms");

    private static String language(Object value) {
        String locale = String.valueOf(value == null ? "en" : value).toLowerCase(Locale.ROOT);
        return LANGUAGES.contains(locale) ? locale : "en";
    }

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

    private static void add(Map<String, Map<String, String>> bySource, String key, Object raw,
            Object sourceLanguage, String target) {
        String text = raw == null ? "" : String.valueOf(raw).trim();
        String source = language(sourceLanguage);
        if (text.codePoints().anyMatch((c) ->c >= 13312 && c <= 40959)) source = "zh";
        if (text.isEmpty() || source.equals(target)) {
            return;
        }
        bySource.computeIfAbsent(source, (x) ->new LinkedHashMap<>()).put(key, text);
    }

    private Map<String, String> translated(Map<String, Map<String, String>> bySource, String target) {
        Map<String, String> results = new LinkedHashMap<>();
        for (var e : bySource.entrySet()) {
            results.putAll(translator.translate(e.getValue(), e.getKey(), target));
        }
        return results;
    }

    @GetMapping("/feedback")
    public Result cases(@RequestParam String ids, @RequestParam String locale,
            @RequestParam(defaultValue = "false") boolean withHistory, HttpServletRequest req) {
        if (!LANGUAGES.contains(locale)) {
            throw new CustomException("400", "Invalid language");
        }
        List<Integer> requested = ids(ids);
        Map<String, Map<String, String>> bySource = new LinkedHashMap<>();
        Map<String, Object> output = new LinkedHashMap<>();
        for (Integer id : requested) {
            Map<String, Object> record = feedback.translationSource(id);
            if (record == null) {
                continue;
            }
            if (!Phase5Service.staff(req) && !("USER".equals(Phase5Service.role(req)) &&
                    ((Number)record.get("userId")).intValue() == Phase5Service.id(req))) {
                throw new CustomException("403", "Not your feedback");
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("fields", new LinkedHashMap<String, String>());
            result.put("history", new LinkedHashMap<String, String>());
            output.put(String.valueOf(id), result);
            for (String field : List.of("title", "location", "description")) {
                add(bySource, "f" + id + "_" + field, record.get(field), record.get("contentLang"), locale);
            }
            add(bySource, "f" + id + "_staffReply", record.get("staffReply"), record.get("replyLang"), locale);
            if (withHistory) {
                for (Map<String, Object> item : feedback.history(id)) {
                    if ("USER".equals(String.valueOf(item.get("operatorRole"))) &&
                            "SUBMITTED".equals(String.valueOf(item.get("newStatus")))) {
                        continue;
                    }
                    add(bySource, "h" + id + "_" + item.get("id"), item.get("note"),
                            item.get("noteLang"), locale);
                }
            }
        }
        Map<String, String> translations = translated(bySource, locale);
        for (Integer id : requested) {
            @SuppressWarnings("unchecked") Map<String, Object> result = (Map<String, Object>)output.get(String.valueOf(id));
            if (result == null) {
                continue;
            }
            @SuppressWarnings("unchecked") Map<String, String> fields = (Map<String, String>)result.get("fields");
            @SuppressWarnings("unchecked") Map<String, String> history = (Map<String, String>)result.get("history");
            for (String field : List.of("title", "location", "description", "staffReply")) {
                String value = translations.get("f" + id + "_" + field);
                if (value != null) {
                    fields.put(field, value);
                }
            }
            for (var e : translations.entrySet()) {
                String prefix = "h" + id + "_";
                if (e.getKey().startsWith(prefix)) {
                    history.put(e.getKey().substring(prefix.length()), e.getValue());
                }
            }
        }
        return Result.success(output);
    }

    /**
     * Public map pins are already published to visitors. Only such IDs can be translated anonymously.
     */
    @GetMapping("/public-pins")
    public Result pins(@RequestParam String ids, @RequestParam String locale) {
        if (!LANGUAGES.contains(locale)) {
            throw new CustomException("400", "Invalid language");
        }
        Map<String, Map<String, String>> bySource = new LinkedHashMap<>();
        Map<String, Map<String, String>> result = new LinkedHashMap<>();
        for (Integer id : ids(ids)) {
            Map<String, Object> row = mapPins.publicPinById(id);
            if (row == null) {
                continue;
            }
            result.put(String.valueOf(id), new LinkedHashMap<>());
            for (String field : List.of("title", "location")) {
                add(bySource, "p" + id + "_" + field, row.get(field), row.get("contentLang"), locale);
            }
        }
        Map<String, String> translated = translated(bySource, locale);
        for (var e : translated.entrySet()) {
            String key = e.getKey();
            String split = key.substring(1);
            int index = split.indexOf('_');
            if (index < 1) {
                continue;
            }
            Map<String, String> fields = result.get(split.substring(0, index));
            if (fields != null) {
                fields.put(split.substring(index + 1), e.getValue());
            }
        }
        return Result.success(result);
    }
}
