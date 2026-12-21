package com.example.controller;

import com.example.common.MutiaraStations;
import com.example.common.Result;
import com.example.exception.CustomException;
import com.example.mapper.StationFeedbackMapper;
import com.example.service.IndexTranslateService;
import com.example.service.TranslationPrivacy;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/lrt/stations")
public class StationController {

    @Resource
    private StationFeedbackMapper stationFeedback;

    @Resource
    private IndexTranslateService translator;

    /**
     * Public station overview: summary counts for linked cases, and the titles
     * of only those cases explicitly opted in for station-wide publication.
     */
    @GetMapping("/public/{rawCode}")
    public Result overview(
            @PathVariable String rawCode,
            @RequestHeader(value = "X-Language", defaultValue = "en") String language
    ) {
        String code = MutiaraStations.normalize(rawCode);
        if (!MutiaraStations.valid(code)) {
            throw new CustomException("400", "Unknown station code");
        }

        String locale = normalizeLocale(language);
        Map<String, Object> summary = stationFeedback.summary(code);
        List<Map<String, Object>> cases = stationFeedback.publicCases(code);

        Map<String, Map<String, String>> groups = new LinkedHashMap<>();
        for (Map<String, Object> report : cases) {
            String original = String.valueOf(report.getOrDefault("title", ""));
            String source = normalizeLocale(String.valueOf(report.get("contentLang")));
            if (containsChinese(original)) {
                source = "zh";
            }
            report.put("displayTitle", original);
            report.put("privacyProtected", !source.equals(locale));
            if (!source.equals(locale) && TranslationPrivacy.canTranslatePublicText(original)) {
                groups.computeIfAbsent(source, ignored -> new LinkedHashMap<>())
                        .put(String.valueOf(report.get("id")), original);
            }
            report.remove("title");
        }

        for (var group : groups.entrySet()) {
            Map<String, String> translated = translator.translate(group.getValue(), group.getKey(), locale);
            for (Map<String, Object> report : cases) {
                String value = translated.get(String.valueOf(report.get("id")));
                if (value != null && !value.isBlank()) {
                    report.put("displayTitle", value);
                    report.put("privacyProtected", false);
                }
            }
        }

        Map<String, Object> output = new LinkedHashMap<>();
        output.put("stationCode", code);
        output.put("total", summary == null ? 0 : summary.getOrDefault("total", 0));
        output.put("openCount", summary == null ? 0 : summary.getOrDefault("openCount", 0));
        output.put("publicCount", summary == null ? 0 : summary.getOrDefault("publicCount", 0));
        output.put("publicCases", cases);
        return Result.success(output);
    }

    private static boolean containsChinese(String text) {
        return text.codePoints().anyMatch(codepoint ->
                codepoint >= 0x3400 && codepoint <= 0x9FFF);
    }

    private static String normalizeLocale(String input) {
        String value = input == null ? "" : input.toLowerCase(Locale.ROOT);
        if (value.startsWith("zh")) {
            return "zh";
        }
        if (value.startsWith("ms")) {
            return "ms";
        }
        return "en";
    }
}
