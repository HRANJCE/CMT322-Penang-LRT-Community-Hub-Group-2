package com.example.controller;

import com.example.common.Result;
import com.example.entity.Notice;
import com.example.exception.CustomException;
import com.example.mapper.ConstructionMapper;
import com.example.service.LocalizationService;
import com.example.service.NoticeService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;
import java.util.*;

/**
 * Read-only storage lookup; never invokes the upstream translator.
 */
@RestController
@RequestMapping("/lrt/translation")
public class IndexPublicTranslationController {

    @Resource
    private NoticeService notices;

    @Resource
    private ConstructionMapper construction;

    @Resource
    private LocalizationService localization;

    private static final List<String> NOTICE_FIELDS = List.of("title", "content");
    private static final List<String> CONSTRUCTION_FIELDS = List.of("title", "zone", "roadName",
            "details", "alternateRoute");

    @GetMapping("/public")
    public Result publicContent(@RequestParam String type, @RequestParam String ids,
            @RequestParam String locale) {
        if (!Set.of("notice", "construction").contains(type) || !Set.of("en", "zh", "ms").contains(locale)) {
            throw new CustomException("400", "Unsupported translation request");
        }
        if (ids.length() > 120) {
            throw new CustomException("400", "Too many records");
        }
        LinkedHashSet<Integer> requested = new LinkedHashSet<>();
        try {
            for (String raw : ids.split(",")) {
                int id = Integer.parseInt(raw.trim());
                if (id < 1) {
                    throw new NumberFormatException("Invalid id");
                }
                requested.add(id);
            }
        } catch (NumberFormatException e) {
            throw new CustomException("400", "Invalid record id");
        }
        if (requested.isEmpty() || requested.size() > 10) {
            throw new CustomException("400", "Specify 1 to 10 records");
        }
        List<String> fields = "notice".equals(type) ? NOTICE_FIELDS : CONSTRUCTION_FIELDS;
        String suffix = "zh".equals(locale) ? "Zh" : "ms".equals(locale) ? "Ms" : "En";
        Map<String, Map<String, String>> translations = new LinkedHashMap<>();
        for (Integer id : requested) {
            Map<String, String> original = source(type, id);
            if (original == null) continue; // do not expose nonexistent records
            String key = String.valueOf(id);
            Map<String, String> localized = new LinkedHashMap<>();
            Map<String, Object> manual = localization.translations(type, id);
            for (String field : fields) {
                String manualValue = (String)manual.get(field + suffix);
                if (manualValue != null && !manualValue.isBlank()) {
                    localized.put(field + suffix, manualValue);
                }
            }
            translations.put(key, localized);
        }
        return Result.success(translations);
    }

    private Map<String, String> source(String type, int id) {
        if ("notice".equals(type)) {
            Notice n = notices.selectById(id);
            if (n == null) {
                return null;
            }
            Map<String, String> m = new HashMap<>();
            m.put("title", n.getTitle());
            m.put("content", n.getContent());
            return m;
        }
        Map<String, Object> row = construction.byId(id);
        if (row == null) {
            return null;
        }
        Map<String, String> m = new HashMap<>();
        for (String field : CONSTRUCTION_FIELDS) {
            Object value = row.get(field);
            m.put(field, value == null ? null : String.valueOf(value));
        }
        return m;
    }
}
