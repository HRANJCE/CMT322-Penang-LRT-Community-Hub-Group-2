package com.example.mapper;

import org.apache.ibatis.annotations.*;
import java.util.*;

public interface Phase5Mapper {

    @Select("SELECT COUNT(*) FROM feedback_attachment WHERE feedback_id=#{feedbackId}")
    int attachmentCount(@Param("feedbackId") int feedbackId);

    @Select("SELECT id,file_name AS fileName FROM feedback_attachment WHERE feedback_id IS NULL " +
            "AND created_at < DATE_SUB(NOW(), INTERVAL 24 HOUR) LIMIT #{limit}")
    List<Map<String, Object>> expiredPending(@Param("limit") int limit);

    @Delete("DELETE FROM feedback_attachment WHERE id=#{id} AND feedback_id IS NULL " +
            "AND created_at < DATE_SUB(NOW(), INTERVAL 24 HOUR)")
    int deleteExpiredPending(@Param("id") int id);

    @Update("UPDATE feedback_attachment SET history_id=#{historyId} WHERE id=#{id} AND feedback_id=#{feedbackId}")
    int markAttachmentHistory(@Param("id") int id, @Param("feedbackId") int feedbackId,
            @Param("historyId") int historyId);

    @Select("SELECT COUNT(*) FROM feedback_attachment WHERE file_name=#{fileName}")
    int privateFilenameExists(@Param("fileName") String fileName);

    @Delete("DELETE FROM feedback_attachment WHERE id=#{id} AND user_id=#{userId} AND feedback_id IS NULL")
    int deletePending(@Param("id") int id, @Param("userId") int userId);

    @Insert("INSERT INTO feedback_attachment(user_id,file_name,original_name,mime_type,"
            + "size_bytes) VALUES(#{userId},#{fileName},#{originalName},#{mimeType},#{sizeBytes})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int createAttachment(Map<String, Object> row);

    @Select("SELECT id,feedback_id AS feedbackId,user_id AS userId,file_name AS fileName,"
            + "original_name AS originalName,mime_type AS mimeType,size_bytes AS sizeBytes FROM "
            + "feedback_attachment WHERE id=#{id}")
    Map<String, Object> attachment(@Param("id") int id);

    @Update("UPDATE feedback_attachment SET feedback_id=#{feedbackId} WHERE id=#{id} AND "
            + "user_id=#{userId} AND feedback_id IS NULL")
    int attach(@Param("feedbackId") int feedbackId, @Param("userId") int userId, @Param("id") int id);

    @Select("SELECT id,original_name AS originalName,mime_type AS mimeType,size_bytes AS "
            + "sizeBytes,history_id AS historyId,DATE_FORMAT(created_at,'%Y-%m-%d %H:%i') AS createdAt " +
            "FROM feedback_attachment WHERE feedback_id=#{feedbackId} ORDER BY id")
    List<Map<String, Object>> attachments(@Param("feedbackId") int feedbackId);

    @Insert("INSERT INTO system_notification(recipient_role,recipient_id,title,body,target_url) "
            + "VALUES(#{role},#{recipientId},#{title},#{body},#{url})")
    int notifyOne(@Param("role") String role, @Param("recipientId") int recipientId,
            @Param("title") String title, @Param("body") String body, @Param("url") String url);

    @Insert("INSERT INTO system_notification(recipient_role,recipient_id,title,body,target_url) "
            + "SELECT role,id,#{title},#{body},#{url} FROM admin WHERE role='ADMIN' "
            + "UNION ALL SELECT role,id,#{title},#{body},#{url} FROM staff WHERE role='STAFF'")
    int notifyTeam(@Param("title") String title, @Param("body") String body, @Param("url") String url);

    @Insert("INSERT INTO system_notification(recipient_role,recipient_id,title,body,target_url) " +
            "SELECT role,id,#{title},#{body},#{url} FROM admin WHERE role='ADMIN'")
    int notifyAdmins(@Param("title") String title, @Param("body") String body, @Param("url") String url);

    @Insert("INSERT INTO system_notification(recipient_role,recipient_id,title,body,target_url) " +
            "SELECT role,id,#{title},#{body},#{url} FROM staff WHERE role='STAFF' AND id=#{staffId}")
    int notifyStaff(@Param("staffId") int staffId, @Param("title") String title,
            @Param("body") String body, @Param("url") String url);

    @Select("SELECT id,title,body,target_url AS targetUrl,is_read AS isRead,DATE_FORMAT("
            + "created_at,'%Y-%m-%d %H:%i') AS createdAt FROM system_notification WHERE "
            + "recipient_role=#{role} AND recipient_id=#{id} ORDER BY id DESC LIMIT #{limit} "
            + "OFFSET #{offset}")
    List<Map<String, Object>> inbox(@Param("role") String role, @Param("id") int id,
            @Param("limit") int limit, @Param("offset") int offset);

    @Select("SELECT COUNT(*) FROM system_notification WHERE recipient_role=#{role} AND "
            + "recipient_id=#{id} AND is_read=0")
    int unread(@Param("role") String role, @Param("id") int id);

    @Update("UPDATE system_notification SET is_read=1 WHERE id=#{notificationId} AND "
            + "recipient_role=#{role} AND recipient_id=#{id}")
    int markRead(@Param("notificationId") long notificationId, @Param("role") String role, @Param("id") int id);

    @Update("UPDATE system_notification SET is_read=1 WHERE recipient_role=#{role} AND "
            + "recipient_id=#{id} AND is_read=0")
    int markAll(@Param("role") String role, @Param("id") int id);

    @Insert("INSERT INTO audit_log(actor_role,actor_id,action,target_type,target_id,details,"
            + "ip_address) VALUES(#{role},#{id},#{action},#{targetType},#{targetId},#{details},"
            + "#{ip})")
    int audit(@Param("role") String role, @Param("id") int id, @Param("action") String action,
            @Param("targetType") String targetType, @Param("targetId") Integer targetId,
            @Param("details") String details, @Param("ip") String ip);

    @Select("SELECT id,actor_role AS actorRole,actor_id AS actorId,action,target_type AS "
            + "targetType,target_id AS targetId,details,ip_address AS ipAddress,DATE_FORMAT("
            + "created_at,'%Y-%m-%d %H:%i:%s') AS createdAt FROM audit_log ORDER BY id DESC "
            + "LIMIT #{limit} OFFSET #{offset}")
    List<Map<String, Object>> audits(@Param("limit") int limit, @Param("offset") int offset);

    @Select("SELECT COUNT(*) FROM audit_log")
    int auditCount();

    @Select("SELECT id, user_id AS userId FROM password_reset_token WHERE token_hash=#{hash} AND"
            + " used_at IS NULL AND expires_at>NOW() FOR UPDATE")
    Map<String, Object> validReset(@Param("hash") String hash);

    @Select("SELECT COUNT(*) FROM password_reset_token WHERE user_id=#{id} AND "
            + "created_at>DATE_SUB(NOW(),INTERVAL 60 SECOND)")
    int recentResets(@Param("id") int id);

    @Insert("INSERT INTO password_reset_token(user_id,token_hash,expires_at) VALUES(#{id},"
            + "#{hash},DATE_ADD(NOW(),INTERVAL 15 MINUTE))")
    int storeReset(@Param("id") int id, @Param("hash") String hash);

    @Update("UPDATE password_reset_token SET used_at=NOW() WHERE id=#{id} AND used_at IS NULL")
    int consumeReset(@Param("id") long id);

    @Update("UPDATE password_reset_token SET used_at=NOW() WHERE user_id=#{id} AND used_at IS NULL")
    int revokeResets(@Param("id") int id);
}
