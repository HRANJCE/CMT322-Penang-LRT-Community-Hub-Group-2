package com.example.controller;

import com.example.common.Result;
import com.example.exception.CustomException;
import com.example.mapper.ConstructionMapper;
import com.example.service.LocalizationService;
import org.springframework.transaction.annotation.Transactional;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/lrt/construction")
public class ConstructionController {

    @Resource
    private ConstructionMapper mapper;

    @Resource
    private LocalizationService localization;
    @Resource private com.example.service.OfficialTranslationService translations;

    @Resource
    private com.example.service.Phase5Service phase5;
    private static final Set<String> TYPES = Set.of("LANE_RESTRICTION", "ROAD_CLOSURE",
            "PEDESTRIAN_ACCESS", "GENERAL");
    private static final Set<String> STATUSES = Set.of("PLANNED", "ONGOING", "COMPLETED");

    @GetMapping("/list")
    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Result list(@RequestParam(defaultValue = "") String zone,
            @RequestParam(defaultValue = "") String keyword, @RequestHeader(value = "X-Language",
            defaultValue = "en") String lang) {
        return Result.success(localization.attachAll(
                "construction",
                mapper.list(
                        zone.trim(),
                        keyword.trim(),
                        lang.toLowerCase(Locale.ROOT).startsWith("zh") ? "zh" :
                                lang.toLowerCase(Locale.ROOT).startsWith("ms") ? "ms" : "en"
                )
        ));
    }

    @GetMapping("/detail/{id}")
    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Result one(@PathVariable int id) {
        return Result.success(localization.attach("construction", mapper.byId(id)));
    }

    private void validate(Map<String, Object> body) {
        for (String field : List.of("title", "zone", "roadName", "impactType", "startTime",
                "endTime", "status", "details")) {
            if (body.get(field) == null || String.valueOf(body.get(field)).isBlank()) {
                throw new CustomException("400", "Missing field: " + field);
            }
        }
        if (!TYPES.contains(body.get("impactType")) || !STATUSES.contains(body.get("status"))) {
            throw new CustomException("400", "Invalid type or status");
        }
        if (String.valueOf(body.get("title")).length() > 180 || String.valueOf(body.get("zone")).length() > 120 ||
                String.valueOf(body.get("roadName")).length() > 160 || String.valueOf(body.get("details")).length() > 5000 ||
                Objects.toString(body.get("alternateRoute"),"").length() > 5000) {
            throw new CustomException("400", "Text is too long");
        }
        try {
            java.time.LocalDateTime start = java.time.LocalDateTime.parse(String.valueOf(body.get("startTime")).replace(' ', 'T'));
            java.time.LocalDateTime end = java.time.LocalDateTime.parse(String.valueOf(body.get("endTime")).replace(' ', 'T'));
            if (end.isBefore(start)) {
                throw new CustomException("400", "End time must follow start time");
            }
        } catch (java.time.format.DateTimeParseException e) {
            throw new CustomException("400", "Invalid date time");
        }
    }

    @PostMapping("/admin/add")
    @Transactional
    public Result add(@RequestBody Map<String, Object> body, jakarta.servlet.http.HttpServletRequest req) {
        validate(body);
        mapper.create(body);
        int id = ((Number)body.get("id")).intValue();
        translations.saved("construction", id);
        phase5.audit(req, "CONSTRUCTION_CREATE", "construction_update", id, null);
        return Result.success();
    }

    @PutMapping("/admin/update")
    @Transactional
    public Result update(@RequestBody Map<String, Object> body, jakarta.servlet.http.HttpServletRequest req) {
        validate(body);
        if (body.get("id") == null) {
            throw new CustomException("400", "Missing id");
        }
        int id = ((Number)body.get("id")).intValue();
        Map<String,Object> old = mapper.lock(id);
        if (old == null) throw new CustomException("404","Construction item not found");
        mapper.update(body);
        localization.invalidateChanged("construction",id,old,body);
        translations.saved("construction",id);
        phase5.audit(req, "CONSTRUCTION_UPDATE", "construction_update", id, null);
        return Result.success();
    }

    @DeleteMapping("/admin/delete/{id}")
    @Transactional
    public Result delete(@PathVariable int id, jakarta.servlet.http.HttpServletRequest req) {
        try {
            mapper.delete(id);
            localization.remove("construction", id);
            phase5.audit(req, "CONSTRUCTION_DELETE", "construction_update", id, null);
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            throw new CustomException("400", "This item has linked feedback. Keep it or unlink feedback first.");
        }
        return Result.success();
    }
}
