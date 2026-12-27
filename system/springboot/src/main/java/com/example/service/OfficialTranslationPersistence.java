package com.example.service;

import com.example.mapper.OfficialTranslationMapper;
import com.example.mapper.ConstructionMapper;
import com.example.mapper.NoticeMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Objects;

/** Serialize only the short result-write against original edits/deletes, never the upstream call. */
@Service
public class OfficialTranslationPersistence {
    @Resource private OfficialTranslationMapper mapper;
    @Resource private NoticeMapper notices;
    @Resource private ConstructionMapper construction;
    @Transactional
    public boolean save(String type,int id,String field,String locale,String raw,String translated) {
        if ("notice".equals(type)) {
            var current=notices.lock(id);
            if(current==null) return false;
            String value="title".equals(field)?current.getTitle():current.getContent();
            return Objects.equals(raw,value) && mapper.saveNotice(id,field,locale,raw,translated)>0;
        }
        var current=construction.lock(id);
        return current!=null && Objects.equals(raw,Objects.toString(current.get(field),null))
            && mapper.saveConstruction(id,field,locale,raw,translated)>0;
    }
}
