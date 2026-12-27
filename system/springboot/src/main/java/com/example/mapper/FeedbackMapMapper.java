package com.example.mapper;

import org.apache.ibatis.annotations.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface FeedbackMapMapper {

    // Existing history records are the disclosure audit trail. Never interpret old
    // publication approval as permission to disclose descriptions or private images.
    String DETAIL_EVENT = "SELECT MAX(h.id) FROM feedback_history h WHERE h.feedback_id=f.id "
            + "AND h.action_type IN ('MAP_DETAILS_REQUEST','MAP_DETAILS_APPROVE','MAP_DETAILS_HIDE')";
    String PUBLIC_DETAIL = " FROM community_feedback f JOIN feedback_map_pin p ON p.feedback_id=f.id "
            + "JOIN feedback_history d ON d.id=(" + DETAIL_EVENT + ") "
            + "AND d.action_type='MAP_DETAILS_APPROVE' AND d.operator_role='ADMIN' ";
    String APPROVED = " p.show_on_map=1 AND f.publication_status='APPROVED' ";
    String INITIAL_IMAGE = " AND a.user_id=f.user_id AND ((a.history_id IS NULL AND a.created_at<=f.created_at) OR EXISTS ("
            + "SELECT 1 FROM feedback_history initial WHERE initial.id=a.history_id "
            + "AND initial.feedback_id=f.id AND initial.action_type='SUBMIT' AND initial.operator_role='USER')) "
            + "AND a.mime_type IN ('image/png','image/jpeg','image/webp') ";

    @Select("SELECT COALESCE((SELECT h.action_type FROM feedback_history h WHERE h.id=(" + DETAIL_EVENT
            + ")), 'NOT_REQUESTED') FROM community_feedback f WHERE f.id=#{id}")
    String detailState(@Param("id") int id);

    @Select("SELECT COUNT(*) FROM feedback_map_pin WHERE feedback_id=#{id} AND show_on_map=1")
    int sharingMap(@Param("id") int id);

    @Select("SELECT f.id,f.title,f.category,f.location,f.status,f.description,p.latitude,p.longitude, "
            + "DATE_FORMAT(f.created_at,'%Y-%m-%d %H:%i') AS createdAt "
            + PUBLIC_DETAIL + " WHERE " + APPROVED + " AND f.id=#{id}")
    Map<String, Object> publicDetail(@Param("id") int id);

    // Gate every history query on current pin approval. Return only candidate
    // response events and publication decisions to the server-side assembler.
    @Select("SELECT h.id,h.operator_role AS operatorRole,h.action_type AS actionType,h.note,"
            + "h.new_status AS newStatus,DATE_FORMAT(h.created_at,'%Y-%m-%d %H:%i') AS createdAt "
            + PUBLIC_DETAIL + " JOIN feedback_history h ON h.feedback_id=f.id WHERE " + APPROVED
            + " AND f.id=#{id} AND ((h.operator_role IN ('ADMIN','STAFF') AND "
            + "h.action_type IN ('REPLY','STATUS','REQUEST_APPROVAL','APPROVE','REJECT')) OR "
            + "h.action_type IN ('MAP_DETAILS_REQUEST','MAP_DETAILS_APPROVE','MAP_DETAILS_HIDE','MAP_REPLY_PUBLISH','MAP_REPLY_HIDE')) "
            + "ORDER BY h.id")
    List<Map<String, Object>> publicReplyEvents(@Param("id") int id);

    @Select("SELECT a.id " + PUBLIC_DETAIL + " JOIN feedback_attachment a ON a.feedback_id=f.id "
            + "WHERE " + APPROVED + " AND f.id=#{id}" + INITIAL_IMAGE + " ORDER BY a.id LIMIT 5")
    List<Integer> publicImageIds(@Param("id") int id);

    @Select("SELECT a.file_name AS fileName,a.mime_type AS mimeType " + PUBLIC_DETAIL
            + " JOIN feedback_attachment a ON a.feedback_id=f.id WHERE " + APPROVED
            + " AND f.id=#{feedbackId} AND a.id=#{attachmentId}" + INITIAL_IMAGE)
    Map<String, Object> publicImage(@Param("feedbackId") int feedbackId, @Param("attachmentId") int attachmentId);


    @Select("SELECT f.id, f.title, f.location, COALESCE(fl.author_locale,'en') AS contentLang "
            + "FROM feedback_map_pin p JOIN community_feedback f ON f.id=p.feedback_id LEFT JOIN "
            + "feedback_locale fl ON fl.feedback_id=f.id WHERE p.show_on_map=1 AND f.publication_status='APPROVED' AND f.id=#{id}")
    Map<String, Object> publicPinById(@Param("id") int id);

    @Insert("INSERT INTO feedback_map_pin(feedback_id,latitude,longitude,show_on_map) VALUES("
            + "#{feedbackId},#{latitude},#{longitude},#{showOnMap})")
    int create(@Param("feedbackId") int feedbackId, @Param("latitude") BigDecimal latitude,
            @Param("longitude") BigDecimal longitude, @Param("showOnMap") boolean showOnMap);

    @Select("SELECT f.id, f.title, f.category, f.location, f.status, p.latitude, p.longitude, "
            + "EXISTS(SELECT 1 FROM feedback_history d WHERE d.id=(" + DETAIL_EVENT
            + ") AND d.action_type='MAP_DETAILS_APPROVE' AND d.operator_role='ADMIN') AS detailsPublished, "
            + "COALESCE(fl.author_locale,'en') AS contentLang FROM feedback_map_pin p JOIN "
            + "community_feedback f ON f.id=p.feedback_id LEFT JOIN feedback_locale fl ON "
            + "fl.feedback_id=f.id WHERE p.show_on_map=1 AND f.publication_status='APPROVED' ORDER BY f.id DESC LIMIT 300")
    List<Map<String, Object>> publicPins();
}
