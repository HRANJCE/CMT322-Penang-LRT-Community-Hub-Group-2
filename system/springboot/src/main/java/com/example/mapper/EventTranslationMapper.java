package com.example.mapper;

import org.apache.ibatis.annotations.*;
import java.util.List;
import java.util.Map;

/** Only published event fields are selected for public display or external translation. */
public interface EventTranslationMapper {
    String KEYS = "(SELECT 'title' AS field_name UNION ALL SELECT 'venue' UNION ALL SELECT 'description')";
    String LANGUAGES = "(SELECT 'zh' AS target_locale UNION ALL SELECT 'en' UNION ALL SELECT 'ms')";
    String ORIGINALS = """
            SELECT e.id AS event_id,k.field_name,
              CASE k.field_name WHEN 'title' THEN e.title WHEN 'venue' THEN e.venue ELSE e.description END AS source_text
            FROM community_event e CROSS JOIN
            """ + KEYS + " k WHERE e.status='PUBLISHED'";
    String HASH = "SHA2(CONCAT('event-v1:',CONVERT(source_text USING utf8mb4)),256)";
    String CURRENT_HASH = """
            SHA2(CONCAT('event-v1:',CONVERT(
              CASE t.field_name WHEN 'title' THEN e.title WHEN 'venue' THEN e.venue ELSE e.description END
              USING utf8mb4)),256)
            """;
    String SOURCE_ROWS = "SELECT originals.*, " + HASH + " AS source_hash FROM originals WHERE source_text IS NOT NULL AND TRIM(source_text)!=''";
    String DUE = """
            (t.source_hash IS NULL OR t.source_hash!=s.source_hash OR
             (t.attempt_count<3 AND
              ((t.status IN ('PENDING','RETRY') AND (t.next_attempt_at IS NULL OR t.next_attempt_at<=UTC_TIMESTAMP()))
               OR (t.status='RUNNING' AND t.lease_until<=UTC_TIMESTAMP()))))
            """;

    String CANDIDATES = "WITH originals AS (" + ORIGINALS + "), source_rows AS (" + SOURCE_ROWS + ") " + """
            SELECT s.event_id AS eventId,s.field_name AS fieldName,s.source_text AS sourceText,
                   s.source_hash AS sourceHash,l.target_locale AS targetLocale
            FROM source_rows s CROSS JOIN
            """ + LANGUAGES + """
             l LEFT JOIN community_event_translation t ON t.event_id=s.event_id
              AND t.field_name=s.field_name AND t.target_locale=l.target_locale
            WHERE
            """ + DUE;
    @Select(CANDIDATES + " ORDER BY s.event_id DESC,l.target_locale,s.field_name LIMIT 90")
    List<Map<String,Object>> candidates();

    @Select(CANDIDATES + " AND s.event_id=#{id} ORDER BY l.target_locale,s.field_name")
    List<Map<String,Object>> candidatesFor(@Param("id") int id);

    @Select({"<script>",
            "WITH originals AS (" + ORIGINALS + " AND e.id IN",
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>",
            "), source_rows AS (" + SOURCE_ROWS + ")",
            "SELECT s.event_id AS eventId,s.field_name AS fieldName,s.source_text AS sourceText,",
            "t.translated_text AS translatedText,t.status AS status FROM source_rows s",
            "LEFT JOIN community_event_translation t ON t.event_id=s.event_id AND t.field_name=s.field_name",
            "AND t.target_locale=#{locale} AND t.source_hash=s.source_hash",
            "</script>"})
    List<Map<String,Object>> results(@Param("ids") List<Integer> ids,@Param("locale") String locale);

    @Insert("""
            INSERT IGNORE INTO community_event_translation(event_id,field_name,target_locale,source_hash,status)
            SELECT id,#{field},#{target},#{hash},'PENDING' FROM community_event
            WHERE id=#{id} AND status='PUBLISHED'
            """)
    int insert(@Param("id") int id,@Param("field") String field,@Param("target") String target,@Param("hash") String hash);

    @Update("""
            UPDATE community_event_translation t
            SET t.attempt_count=IF(t.source_hash=#{hash},t.attempt_count+1,1),
                t.source_hash=#{hash},t.translated_text=NULL,t.status='RUNNING',
                t.claim_token=#{token},t.lease_until=DATE_ADD(UTC_TIMESTAMP(),INTERVAL 180 SECOND),t.next_attempt_at=NULL
            WHERE t.event_id=#{id} AND t.field_name=#{field} AND t.target_locale=#{target}
              AND EXISTS (SELECT 1 FROM community_event e WHERE e.id=t.event_id AND e.status='PUBLISHED' AND
            """ + CURRENT_HASH + """
             =#{hash}) AND (t.source_hash!=#{hash} OR
                (t.attempt_count<3 AND
                ((t.status IN ('PENDING','RETRY') AND (t.next_attempt_at IS NULL OR t.next_attempt_at<=UTC_TIMESTAMP()))
                 OR (t.status='RUNNING' AND t.lease_until<=UTC_TIMESTAMP()))))
            """)
    int claim(@Param("id") int id,@Param("field") String field,@Param("target") String target,
              @Param("hash") String hash,@Param("token") String token);

    @Update("""
            UPDATE community_event_translation SET translated_text=#{text,jdbcType=LONGVARCHAR},
              status=CASE WHEN #{status}='RETRY' AND attempt_count>=3 THEN 'FAILED' ELSE #{status} END,
              next_attempt_at=IF(#{status}='RETRY' AND attempt_count<3,
                 DATE_ADD(UTC_TIMESTAMP(),INTERVAL 30 SECOND),NULL),claim_token=NULL,lease_until=NULL
            WHERE event_id=#{id} AND field_name=#{field} AND target_locale=#{target}
              AND source_hash=#{hash} AND claim_token=#{token} AND status='RUNNING'
            """)
    int finish(@Param("id") int id,@Param("field") String field,@Param("target") String target,
               @Param("hash") String hash,@Param("token") String token,@Param("status") String status,@Param("text") String text);

    @Update("""
            UPDATE community_event_translation SET status='FAILED',claim_token=NULL,lease_until=NULL
            WHERE status='RUNNING' AND attempt_count>=3 AND lease_until<=UTC_TIMESTAMP()
            """)
    int expire();
}
