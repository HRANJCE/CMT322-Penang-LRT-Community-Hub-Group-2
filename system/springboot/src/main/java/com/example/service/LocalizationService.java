package com.example.service;

import com.example.mapper.LocalizationMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class LocalizationService {

    @Resource
    private LocalizationMapper mapper;
    private static final Map<String, List<String>> FIELDS = Map.of("construction", List.of("title",
            "zone", "roadName", "details", "alternateRoute"), "notice", List.of("title", "content"));

    private static String suffix(String locale) {
        return "zh".equals(locale) ? "Zh" : "ms".equals(locale) ? "Ms" : "En";
    }

    public Map<String, Object> translations(String type, int id) {
        Map<String, Object> result = new HashMap<>();
        for (String field : FIELDS.getOrDefault(type,List.of())) for (String locale : List.of("en","zh","ms"))
            result.put(field+suffix(locale),null);
        for (Map<String, Object> item : mapper.entries(type, id)) {
            String locale = String.valueOf(item.get("locale"));
            String field = String.valueOf(item.get("fieldName"));
            if (Set.of("zh","ms","en").contains(locale) &&
                    FIELDS.getOrDefault(type, List.of()).contains(field)) {
                result.put(field + suffix(locale), item.get("valueText"));
            }
        }
        return result;
    }

    public Map<String, Object> attach(String type, Map<String, Object> data) {
        if (data != null && data.get("id") instanceof Number id) {
            data.putAll(translations(type, id.intValue()));
        }
        return data;
    }

    public List<Map<String, Object>> attachAll(String type, List<Map<String, Object>> data) {
        if (data != null) {
            for (Map<String, Object> item : data) attach(type, item);
        }
        return data;
    }

    /** Preserve existing manual translations until their original field actually changes. */
    public void invalidateChanged(String type,int id,Map<String,?> old,Map<String,?> current) {
        for(String field:FIELDS.getOrDefault(type,List.of())) {
            if(!Objects.equals(Objects.toString(old.get(field),""),Objects.toString(current.get(field),"")))
                mapper.clearField(type,id,field);
        }
    }

    public void remove(String type, int id) {
        mapper.clear(type, id);
    }
}
