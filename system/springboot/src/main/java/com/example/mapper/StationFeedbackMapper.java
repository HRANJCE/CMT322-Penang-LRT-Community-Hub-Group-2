package com.example.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * Station feedback associations are independent from map/GPS pins.
 * A private association is counted but its report text is never made public.
 */
public interface StationFeedbackMapper {

    @Insert("""
            INSERT INTO station_feedback_link (feedback_id, station_code, share_public)
            VALUES (#{feedbackId}, #{stationCode}, #{sharePublic})
            """)
    int create(
            @Param("feedbackId") int feedbackId,
            @Param("stationCode") String stationCode,
            @Param("sharePublic") boolean sharePublic
    );

    @Select("""
            SELECT COUNT(*) AS total,
                   COALESCE(SUM(CASE WHEN l.share_public = 1 AND f.publication_status = 'APPROVED' THEN 1 ELSE 0 END), 0) AS publicCount,
                   COALESCE(SUM(CASE WHEN f.status NOT IN ('RESOLVED', 'CLOSED')
                            THEN 1 ELSE 0 END), 0) AS openCount
            FROM station_feedback_link l
            JOIN community_feedback f ON f.id = l.feedback_id
            WHERE l.station_code = #{stationCode}
            """)
    Map<String, Object> summary(@Param("stationCode") String stationCode);

    @Select("""
            SELECT f.id,
                   f.title,
                   f.category,
                   f.status,
                   COALESCE(fl.author_locale, 'en') AS contentLang,
                   DATE_FORMAT(f.created_at, '%Y-%m-%d %H:%i') AS createdAt
            FROM station_feedback_link l
            JOIN community_feedback f ON f.id = l.feedback_id
            LEFT JOIN feedback_locale fl ON fl.feedback_id = f.id
            WHERE l.station_code = #{stationCode}
              AND l.share_public = 1
              AND f.publication_status = 'APPROVED'
            ORDER BY f.id DESC
            LIMIT 20
            """)
    List<Map<String, Object>> publicCases(@Param("stationCode") String stationCode);
}
