package com.example.mapper;

import org.apache.ibatis.annotations.*;
import java.util.List;
import java.util.Map;

/** Existing localized_content is the durable per-field, per-language store. */
public interface OfficialTranslationMapper {
    String SOURCE = """
        SELECT 'notice' AS resource_type,n.id AS resource_id,k.field_name,
            CONVERT(CASE k.field_name WHEN 'title' THEN n.title ELSE n.content END USING utf8mb4) COLLATE utf8mb4_0900_ai_ci AS source_text
        FROM notice n CROSS JOIN (SELECT 'title' AS field_name UNION ALL SELECT 'content') k
        UNION ALL
        SELECT 'construction',c.id,k.field_name,CONVERT(CASE k.field_name
            WHEN 'title' THEN c.title WHEN 'zone' THEN c.zone WHEN 'roadName' THEN c.road_name
            WHEN 'details' THEN c.details ELSE c.alternate_route END USING utf8mb4) COLLATE utf8mb4_0900_ai_ci
        FROM construction_update c CROSS JOIN (SELECT 'title' AS field_name UNION ALL SELECT 'zone'
            UNION ALL SELECT 'roadName' UNION ALL SELECT 'details' UNION ALL SELECT 'alternateRoute') k
        """;
    String MISSING = "WITH originals AS ("+SOURCE+"), locales AS (SELECT 'en' AS locale UNION ALL SELECT 'zh' UNION ALL SELECT 'ms') " + """
        SELECT s.resource_type AS resourceType,s.resource_id AS resourceId,s.field_name AS fieldName,
           s.source_text AS sourceText,l.locale AS targetLocale
        FROM originals s CROSS JOIN locales l LEFT JOIN localized_content t
          ON t.resource_type=s.resource_type AND t.resource_id=s.resource_id AND t.field_name=s.field_name AND t.locale=l.locale
        WHERE s.source_text IS NOT NULL AND TRIM(s.source_text)<>'' AND t.resource_id IS NULL
        """;
    @Select(MISSING+" AND s.resource_type=#{type} AND s.resource_id=#{id} ORDER BY l.locale,s.field_name")
    List<Map<String,Object>> forRecord(@Param("type") String type,@Param("id") int id);
    @Select(MISSING+" ORDER BY s.resource_type,s.resource_id DESC,l.locale,s.field_name LIMIT 120 OFFSET #{offset}")
    List<Map<String,Object>> missing(@Param("offset") int offset);

    // INSERT SELECT checks the source again at write time; the save transaction locks the same
    // source record before clearing changed fields. Never overwrite a manual/ready translation.
    @Insert("""
        INSERT IGNORE INTO localized_content(resource_type,resource_id,locale,field_name,value_text)
        SELECT 'notice',id,#{locale},#{field},#{text} FROM notice WHERE id=#{id}
          AND BINARY (CASE #{field} WHEN 'title' THEN title WHEN 'content' THEN content END)=BINARY #{raw}
        """)
    int saveNotice(@Param("id") int id,@Param("field") String field,@Param("locale") String locale,
                   @Param("raw") String raw,@Param("text") String text);

    @Insert("""
        INSERT IGNORE INTO localized_content(resource_type,resource_id,locale,field_name,value_text)
        SELECT 'construction',id,#{locale},#{field},#{text} FROM construction_update WHERE id=#{id}
          AND BINARY (CASE #{field} WHEN 'title' THEN title WHEN 'zone' THEN zone WHEN 'roadName' THEN road_name
             WHEN 'details' THEN details WHEN 'alternateRoute' THEN alternate_route END)=BINARY #{raw}
        """)
    int saveConstruction(@Param("id") int id,@Param("field") String field,@Param("locale") String locale,
                         @Param("raw") String raw,@Param("text") String text);
}
