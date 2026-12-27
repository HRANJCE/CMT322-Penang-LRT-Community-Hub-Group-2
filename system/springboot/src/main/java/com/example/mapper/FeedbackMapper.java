package com.example.mapper;

import org.apache.ibatis.annotations.*;
import java.util.*;

public interface FeedbackMapper {

    @Update("UPDATE community_feedback SET version=version+1 WHERE id=#{id} AND version=#{version}")
    int touchVersion(@Param("id") int id, @Param("version") int version);


    @Select("SELECT f.id, f.user_id AS userId, f.title, f.location, f.description, f.staff_reply"
            + " AS staffReply, COALESCE(fl.author_locale,'en') AS contentLang, COALESCE("
            + "fl.reply_locale,'en') AS replyLang FROM community_feedback f LEFT JOIN "
            + "feedback_locale fl ON fl.feedback_id=f.id WHERE f.id=#{id}")
    Map<String, Object> translationSource(@Param("id") int id);

    @Insert("INSERT INTO community_feedback(user_id,construction_id,title,category,location,"
            + "description,status) VALUES(#{userId},#{constructionId},#{title},#{category},"
            + "#{location},#{description},'SUBMITTED')")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int create(Map<String, Object> input);

    @Select("SELECT f.id,f.user_id AS userId,f.construction_id AS constructionId,f.title,"
            + "f.category,f.location,f.description,f.status,f.staff_reply AS staffReply,f.version,f.assigned_staff_id AS assignedStaffId,COALESCE(f.publication_status,'NOT_REQUESTED') AS publicationStatus,"
            + "DATE_FORMAT(f.created_at,'%Y-%m-%d %H:%i') AS createdAt, DATE_FORMAT(f.updated_at"
            + ",'%Y-%m-%d %H:%i') AS updatedAt,c.name AS reporter,COALESCE(fl.author_locale,"
            + "'en') AS contentLang,COALESCE(fl.reply_locale,'en') AS replyLang,p.latitude,"
            + "p.longitude,COALESCE(p.show_on_map,0) AS showOnMap,"
            + "COALESCE((SELECT h.action_type FROM feedback_history h WHERE h.id=(" + FeedbackMapMapper.DETAIL_EVENT + ")), 'NOT_REQUESTED') AS mapDetailState,"
            + "(SELECT COUNT(*) FROM feedback_attachment a WHERE a.feedback_id=f.id) AS attachmentCount,"
            + "sf.station_code AS stationCode FROM community_feedback f JOIN "
            + "community_user c ON c.id=f.user_id LEFT JOIN feedback_locale fl ON "
            + "fl.feedback_id=f.id LEFT JOIN feedback_map_pin p ON p.feedback_id=f.id "
            + "LEFT JOIN station_feedback_link sf ON sf.feedback_id=f.id WHERE "
            + "f.user_id=#{userId} ORDER BY f.id DESC")
    List<Map<String, Object>> mine(@Param("userId") int userId);

    @Select("SELECT f.id,f.user_id AS userId,f.construction_id AS constructionId,f.title,"
            + "f.category,f.location,f.description,f.status,f.staff_reply AS staffReply,f.version,f.assigned_staff_id AS assignedStaffId,COALESCE(f.publication_status,'NOT_REQUESTED') AS publicationStatus,"
            + "DATE_FORMAT(f.created_at,'%Y-%m-%d %H:%i') AS createdAt, DATE_FORMAT(f.updated_at"
            + ",'%Y-%m-%d %H:%i') AS updatedAt,c.name AS reporter,COALESCE(fl.author_locale,"
            + "'en') AS contentLang,COALESCE(fl.reply_locale,'en') AS replyLang,p.latitude,"
            + "p.longitude,COALESCE(p.show_on_map,0) AS showOnMap,"
            + "COALESCE((SELECT h.action_type FROM feedback_history h WHERE h.id=(" + FeedbackMapMapper.DETAIL_EVENT + ")), 'NOT_REQUESTED') AS mapDetailState,"
            + "(SELECT COUNT(*) FROM feedback_attachment a WHERE a.feedback_id=f.id) AS attachmentCount,"
            + "sf.station_code AS stationCode FROM community_feedback f JOIN "
            + "community_user c ON c.id=f.user_id LEFT JOIN feedback_locale fl ON "
            + "fl.feedback_id=f.id LEFT JOIN feedback_map_pin p ON p.feedback_id=f.id "
            + "LEFT JOIN station_feedback_link sf ON sf.feedback_id=f.id ORDER BY "
            + "f.id DESC")
    List<Map<String, Object>> adminList();

    @Update("UPDATE community_feedback SET publication_status='PENDING' WHERE id=#{id} " +
            "AND publication_status='NOT_REQUESTED'")
    int requestPublication(@Param("id") int id);

    @Select("SELECT id,user_id AS userId,status,version,assigned_staff_id AS assignedStaffId,publication_status AS publicationStatus FROM community_feedback WHERE id=#{id}")
    Map<String, Object> byId(@Param("id") int id);

    @Update("UPDATE community_feedback SET status=#{status},staff_reply=#{reply},version=version+1," +
            "approved_by=CASE WHEN #{status}='RESOLVED' THEN #{actorId} ELSE approved_by END," +
            "approved_at=CASE WHEN #{status}='RESOLVED' THEN NOW() ELSE approved_at END " +
            "WHERE id=#{id} AND version=#{version} AND status=#{oldStatus}")
    int changeStatus(@Param("id") int id, @Param("oldStatus") String oldStatus,
            @Param("status") String status, @Param("reply") String reply,
            @Param("version") int version, @Param("actorId") int actorId);

    @Update("UPDATE community_feedback SET assigned_staff_id=#{staffId},version=version+1 " +
            "WHERE id=#{id} AND version=#{version} AND status NOT IN ('RESOLVED','CLOSED')")
    int assign(@Param("id") int id, @Param("staffId") Integer staffId, @Param("version") int version);

    @Update("UPDATE community_feedback SET assigned_staff_id=#{staffId},status='UNDER_REVIEW',version=version+1 " +
            "WHERE id=#{id} AND version=#{version} AND status='SUBMITTED' AND assigned_staff_id IS NULL")
    int claim(@Param("id") int id, @Param("staffId") int staffId, @Param("version") int version);

    @Select("SELECT id,username,name FROM staff WHERE role='STAFF' ORDER BY id")
    List<Map<String, Object>> staffAccounts();

    @Update("UPDATE community_feedback SET publication_status=#{status},version=version+1 " +
            "WHERE id=#{id} AND version=#{version} AND publication_status='PENDING'")
    int publish(@Param("id") int id, @Param("version") int version, @Param("status") String status);

    @Select("SELECT (EXISTS(SELECT 1 FROM station_feedback_link WHERE feedback_id=#{id} AND share_public=1) " +
            "OR EXISTS(SELECT 1 FROM feedback_map_pin WHERE feedback_id=#{id} AND show_on_map=1))")
    int publicationRequested(@Param("id") int id);


    @Insert("INSERT INTO feedback_history(feedback_id,old_status,new_status,note,operator_role,operator_id,action_type) "
            + "VALUES(#{feedbackId},#{oldStatus},#{newStatus},#{note},#{operatorRole},#{operatorId},#{actionType})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int log(Map<String, Object> event);

    @Select("SELECT h.id,h.old_status AS oldStatus,h.new_status AS newStatus,h.note,"
            + "h.operator_role AS operatorRole,h.operator_id AS operatorId,h.action_type AS actionType,DATE_FORMAT(h.created_at,'%Y-%m-%d %H:%i') AS "
            + "createdAt,COALESCE(hl.note_locale,'en') AS noteLang,"
            + "(SELECT COUNT(*) FROM feedback_attachment a WHERE a.feedback_id=h.feedback_id AND "
            + "(a.history_id=h.id OR (a.history_id IS NULL AND h.old_status IS NULL AND h.new_status='SUBMITTED' "
            + "AND h.id=(SELECT MIN(initial.id) FROM feedback_history initial WHERE initial.feedback_id=h.feedback_id "
            + "AND initial.old_status IS NULL AND initial.new_status='SUBMITTED')))) AS attachmentCount "
            + "FROM feedback_history h LEFT "
            + "JOIN feedback_history_locale hl ON hl.history_id=h.id WHERE h.feedback_id=#{id} "
            + "ORDER BY h.id ASC")
    List<Map<String, Object>> history(@Param("id") int id);

    @Update("UPDATE community_feedback SET status=#{status},version=version+1," +
            "approved_by=CASE WHEN #{status}='UNDER_REVIEW' THEN NULL ELSE approved_by END," +
            "approved_at=CASE WHEN #{status}='UNDER_REVIEW' THEN NULL ELSE approved_at END " +
            "WHERE id=#{id} AND version=#{version} AND status=#{oldStatus}")
    int residentUpdate(@Param("id") int id, @Param("oldStatus") String oldStatus,
            @Param("status") String status, @Param("version") int version);


    @Select("""
    <script>
    SELECT f.id,f.user_id AS userId,f.construction_id AS constructionId,f.title,f.category,f.location,f.description,f.status,f.staff_reply AS staffReply,f.version,f.assigned_staff_id AS assignedStaffId,COALESCE(f.publication_status,'NOT_REQUESTED') AS publicationStatus,
    DATE_FORMAT(f.created_at,'%Y-%m-%d %H:%i') AS createdAt,DATE_FORMAT(f.updated_at,'%Y-%m-%d %H:%i') AS updatedAt,
    c.name AS reporter,COALESCE(fl.author_locale,'en') AS contentLang,COALESCE(fl.reply_locale,'en') AS replyLang,p.latitude,p.longitude,COALESCE(p.show_on_map,0) AS showOnMap,
    COALESCE((SELECT h.action_type FROM feedback_history h WHERE h.id=(SELECT MAX(d.id) FROM feedback_history d WHERE d.feedback_id=f.id AND d.action_type IN ('MAP_DETAILS_REQUEST','MAP_DETAILS_APPROVE','MAP_DETAILS_HIDE'))), 'NOT_REQUESTED') AS mapDetailState,
    (SELECT COUNT(*) FROM feedback_attachment a WHERE a.feedback_id=f.id) AS attachmentCount, sf.station_code AS stationCode
    FROM community_feedback f JOIN community_user c ON c.id=f.user_id
    LEFT JOIN feedback_locale fl ON fl.feedback_id=f.id LEFT JOIN feedback_map_pin p ON p.feedback_id=f.id
    LEFT JOIN station_feedback_link sf ON sf.feedback_id=f.id
    <where><if test="status != null and status != ''">AND f.status=#{status}</if>
    <if test="category != null and category != ''">AND f.category=#{category}</if>
    <if test="keyword != null and keyword != ''">AND (f.title LIKE CONCAT('%',#{keyword},'%') OR f.location LIKE CONCAT('%',#{keyword},'%') OR c.name LIKE CONCAT('%',#{keyword},'%') OR CAST(f.id AS CHAR)=#{keyword})</if></where>
    ORDER BY f.id DESC LIMIT #{limit} OFFSET #{offset}
    </script>
    """)
    List<Map<String, Object>> filtered(@Param("status") String status, @Param("category") String category,
            @Param("keyword") String keyword, @Param("limit") int limit, @Param("offset") int offset);

    @Select("""
    <script>SELECT COUNT(*) FROM community_feedback f JOIN community_user c ON c.id=f.user_id
    <where><if test="status != null and status != ''">AND f.status=#{status}</if>
    <if test="category != null and category != ''">AND f.category=#{category}</if>
    <if test="keyword != null and keyword != ''">AND (f.title LIKE CONCAT('%',#{keyword},'%') OR f.location LIKE CONCAT('%',#{keyword},'%') OR c.name LIKE CONCAT('%',#{keyword},'%') OR CAST(f.id AS CHAR)=#{keyword})</if></where>
    </script>
    """)
    int filteredCount(@Param("status") String status, @Param("category") String category,
            @Param("keyword") String keyword);

    @Select("SELECT COUNT(*) FROM community_feedback")
    int total();

    @Select("SELECT COUNT(*) FROM community_feedback WHERE status NOT IN ('RESOLVED','CLOSED')")
    int pending();
}
