package com.example.mapper;

import org.apache.ibatis.annotations.*;
import java.util.List;
import java.util.Map;

/** Case-scoped translation storage. Public views may read explicitly approved fields only. */
public interface FeedbackTranslationMapper {
    String LANGUAGES = "(SELECT 'en' AS target_locale UNION ALL SELECT 'zh' UNION ALL SELECT 'ms')";
    String DUE = """
            (t.source_hash IS NULL OR t.source_hash <> s.source_hash OR
             (t.attempt_count < 3 AND
               ((t.status IN ('PENDING','RETRY') AND (t.next_attempt_at IS NULL OR t.next_attempt_at <= UTC_TIMESTAMP()))
                 OR (t.status='RUNNING' AND t.lease_until <= UTC_TIMESTAMP()))))
            """;

    String FEEDBACK_CANDIDATES = """
            WITH originals AS (
              SELECT f.id AS row_id, f.id AS case_id, k.field_name,
                CASE k.field_name WHEN 'title' THEN f.title WHEN 'location' THEN f.location
                     WHEN 'description' THEN f.description ELSE f.staff_reply END AS source_text,
                CASE WHEN k.field_name='staffReply' THEN COALESCE(fl.reply_locale,'en')
                     ELSE COALESCE(fl.author_locale,'en') END AS source_hint
              FROM community_feedback f
              CROSS JOIN (SELECT 'title' AS field_name UNION ALL SELECT 'location'
                 UNION ALL SELECT 'description' UNION ALL SELECT 'staffReply') k
              LEFT JOIN feedback_locale fl ON fl.feedback_id=f.id
            ), source_rows AS (
              SELECT originals.*, SHA2(CONCAT('auto-v2:',source_hint, ':', source_text),256) AS source_hash
              FROM originals WHERE source_text IS NOT NULL AND TRIM(source_text)<>''
            )
            SELECT s.row_id AS rowId, s.case_id AS caseId, s.field_name AS fieldName,
                   s.source_text AS sourceText, s.source_hint AS sourceHint, s.source_hash AS sourceHash,
                   l.target_locale AS targetLocale
            FROM source_rows s CROSS JOIN
            """ + LANGUAGES + """
             l LEFT JOIN feedback_translation t ON t.feedback_id=s.row_id
                 AND t.field_name=s.field_name AND t.target_locale=l.target_locale
             WHERE
            """ + DUE;
    @Select(FEEDBACK_CANDIDATES + " ORDER BY s.row_id DESC, l.target_locale, s.field_name LIMIT 36")
    List<Map<String,Object>> feedbackCandidates();

    @Select(FEEDBACK_CANDIDATES + " AND s.case_id=#{id} ORDER BY s.row_id DESC, l.target_locale, s.field_name")
    List<Map<String,Object>> feedbackCandidatesFor(@Param("id") int id);

    String HISTORY_CANDIDATES = """
            WITH source_rows AS (
              SELECT h.id AS row_id,h.feedback_id AS case_id,h.note AS source_text,
                     COALESCE(hl.note_locale,'en') AS source_hint,
                     SHA2(CONCAT('auto-v2:',COALESCE(hl.note_locale,'en'), ':', h.note),256) AS source_hash
              FROM feedback_history h LEFT JOIN feedback_history_locale hl ON hl.history_id=h.id
              WHERE h.note IS NOT NULL AND TRIM(h.note)<>''
                 AND h.action_type IN ('REPLY','STATUS','REQUEST_APPROVAL','APPROVE','REJECT')
                 AND NOT (h.operator_role='USER' AND h.old_status IS NULL AND h.new_status='SUBMITTED')
            )
            SELECT s.row_id AS rowId, s.case_id AS caseId, 'note' AS fieldName,
                   s.source_text AS sourceText,s.source_hint AS sourceHint,s.source_hash AS sourceHash,
                   l.target_locale AS targetLocale
            FROM source_rows s CROSS JOIN
            """ + LANGUAGES + """
             l LEFT JOIN feedback_history_translation t ON t.history_id=s.row_id
                 AND t.target_locale=l.target_locale
             WHERE
            """ + DUE;
    @Select(HISTORY_CANDIDATES + " ORDER BY s.row_id DESC, l.target_locale LIMIT 36")
    List<Map<String,Object>> historyCandidates();

    @Select(HISTORY_CANDIDATES + " AND s.case_id=#{id} ORDER BY s.row_id DESC, l.target_locale LIMIT 36")
    List<Map<String,Object>> historyCandidatesFor(@Param("id") int id);

    @Select("""
            SELECT field_name AS fieldName,source_hash AS sourceHash,translated_text AS translatedText,
                   status,attempt_count AS attempts
            FROM feedback_translation WHERE feedback_id=#{id} AND target_locale=#{locale}
            """)
    List<Map<String,Object>> feedbackResults(@Param("id") int id,@Param("locale") String locale);

    @Select("""
            SELECT t.history_id AS historyId,t.source_hash AS sourceHash,t.translated_text AS translatedText,
                   t.status,t.attempt_count AS attempts
            FROM feedback_history_translation t JOIN feedback_history h ON h.id=t.history_id
            WHERE h.feedback_id=#{id} AND t.target_locale=#{locale}
            """)
    List<Map<String,Object>> historyResults(@Param("id") int id,@Param("locale") String locale);

    // Reuse only an identical original WITHIN the same private case, never the public cache.
    @Select("""
            SELECT value_text FROM (
              SELECT translated_text AS value_text FROM feedback_translation
              WHERE feedback_id=#{caseId} AND source_hash=#{hash} AND target_locale=#{target} AND status='READY'
              UNION ALL
              SELECT t.translated_text AS value_text FROM feedback_history_translation t
              JOIN feedback_history h ON h.id=t.history_id
              WHERE h.feedback_id=#{caseId} AND t.source_hash=#{hash} AND t.target_locale=#{target} AND t.status='READY'
            ) saved LIMIT 1
            """)
    String sameCaseResult(@Param("caseId") int caseId,@Param("hash") String hash,@Param("target") String target);

    @Insert("""
            INSERT IGNORE INTO feedback_translation (feedback_id,field_name,target_locale,source_hash,status)
            VALUES (#{id},#{field},#{target},#{hash},'PENDING')
            """)
    int insertFeedback(@Param("id") int id,@Param("field") String field,@Param("target") String target, @Param("hash") String hash);

    @Update("""
            UPDATE feedback_translation SET
              attempt_count=IF(source_hash=#{hash},attempt_count+1,1),
              source_hash=#{hash}, translated_text=NULL, status='RUNNING',
              claim_token=#{token}, lease_until=DATE_ADD(UTC_TIMESTAMP(), INTERVAL 180 SECOND),
              next_attempt_at=NULL
            WHERE feedback_id=#{id} AND field_name=#{field} AND target_locale=#{target}
              AND (source_hash<>#{hash} OR
                (attempt_count<3 AND
                  ((status IN ('PENDING','RETRY') AND (next_attempt_at IS NULL OR next_attempt_at<=UTC_TIMESTAMP()))
                     OR (status='RUNNING' AND lease_until<=UTC_TIMESTAMP()))))
            """)
    int claimFeedback(@Param("id") int id,@Param("field") String field,@Param("target") String target, @Param("hash") String hash, @Param("token") String token);

    @Update("""
            UPDATE feedback_translation SET translated_text=#{text}, status=CASE
              WHEN #{status}='RETRY' AND attempt_count>=3 THEN 'FAILED' ELSE #{status} END,
              next_attempt_at=IF(#{status}='RETRY' AND attempt_count<3,
                  DATE_ADD(UTC_TIMESTAMP(), INTERVAL 30 SECOND),NULL),
              claim_token=NULL,lease_until=NULL
            WHERE feedback_id=#{id} AND field_name=#{field} AND target_locale=#{target}
              AND source_hash=#{hash} AND claim_token=#{token} AND status='RUNNING'
            """)
    int finishFeedback(@Param("id") int id,@Param("field") String field,@Param("target") String target, @Param("hash") String hash, @Param("token") String token,
            @Param("status") String status,@Param("text") String text);

    @Update("""
            UPDATE feedback_translation SET status='FAILED',claim_token=NULL,lease_until=NULL
            WHERE status='RUNNING' AND attempt_count>=3 AND lease_until<=UTC_TIMESTAMP()
            """)
    int expireFeedback();

    @Insert("""
            INSERT IGNORE INTO feedback_history_translation (history_id,target_locale,source_hash,status)
            VALUES (#{id},#{target},#{hash},'PENDING')
            """)
    int insertHistory(@Param("id") int id,@Param("target") String target, @Param("hash") String hash);

    @Update("""
            UPDATE feedback_history_translation SET
              attempt_count=IF(source_hash=#{hash},attempt_count+1,1),
              source_hash=#{hash}, translated_text=NULL, status='RUNNING',
              claim_token=#{token}, lease_until=DATE_ADD(UTC_TIMESTAMP(), INTERVAL 180 SECOND),
              next_attempt_at=NULL
            WHERE history_id=#{id} AND target_locale=#{target}
              AND (source_hash<>#{hash} OR
                (attempt_count<3 AND
                  ((status IN ('PENDING','RETRY') AND (next_attempt_at IS NULL OR next_attempt_at<=UTC_TIMESTAMP()))
                     OR (status='RUNNING' AND lease_until<=UTC_TIMESTAMP()))))
            """)
    int claimHistory(@Param("id") int id,@Param("target") String target, @Param("hash") String hash, @Param("token") String token);

    @Update("""
            UPDATE feedback_history_translation SET translated_text=#{text}, status=CASE
              WHEN #{status}='RETRY' AND attempt_count>=3 THEN 'FAILED' ELSE #{status} END,
              next_attempt_at=IF(#{status}='RETRY' AND attempt_count<3,
                  DATE_ADD(UTC_TIMESTAMP(), INTERVAL 30 SECOND),NULL),
              claim_token=NULL,lease_until=NULL
            WHERE history_id=#{id} AND target_locale=#{target}
              AND source_hash=#{hash} AND claim_token=#{token} AND status='RUNNING'
            """)
    int finishHistory(@Param("id") int id,@Param("target") String target, @Param("hash") String hash, @Param("token") String token,
            @Param("status") String status,@Param("text") String text);

    @Update("""
            UPDATE feedback_history_translation SET status='FAILED',claim_token=NULL,lease_until=NULL
            WHERE status='RUNNING' AND attempt_count>=3 AND lease_until<=UTC_TIMESTAMP()
            """)
    int expireHistory();

}
