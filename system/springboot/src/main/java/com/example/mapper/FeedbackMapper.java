package com.example.mapper;
import org.apache.ibatis.annotations.*;
import java.util.*;
public interface FeedbackMapper {
 @Insert("INSERT INTO community_feedback(user_id,construction_id,title,category,location,description,status) VALUES(#{userId},#{constructionId},#{title},#{category},#{location},#{description},'SUBMITTED')")
 @Options(useGeneratedKeys=true,keyProperty="id") int create(Map<String,Object> input);
 @Select("SELECT f.id,f.user_id AS userId,f.construction_id AS constructionId,f.title,f.category,f.location,f.description,f.status,f.staff_reply AS staffReply,DATE_FORMAT(f.created_at,'%Y-%m-%d %H:%i') AS createdAt, DATE_FORMAT(f.updated_at,'%Y-%m-%d %H:%i') AS updatedAt,c.name AS reporter FROM community_feedback f JOIN community_user c ON c.id=f.user_id WHERE f.user_id=#{userId} ORDER BY f.id DESC")
 List<Map<String,Object>> mine(@Param("userId") int userId);
 @Select("SELECT f.id,f.user_id AS userId,f.construction_id AS constructionId,f.title,f.category,f.location,f.description,f.status,f.staff_reply AS staffReply,DATE_FORMAT(f.created_at,'%Y-%m-%d %H:%i') AS createdAt, DATE_FORMAT(f.updated_at,'%Y-%m-%d %H:%i') AS updatedAt,c.name AS reporter FROM community_feedback f JOIN community_user c ON c.id=f.user_id ORDER BY f.id DESC")
 List<Map<String,Object>> adminList();
 @Select("SELECT id,user_id AS userId,status FROM community_feedback WHERE id=#{id}")
 Map<String,Object> byId(@Param("id") int id);
 @Update("UPDATE community_feedback SET status=#{status},staff_reply=#{reply} WHERE id=#{id}")
 int changeStatus(@Param("id") int id,@Param("status") String status,@Param("reply") String reply);
 @Insert("INSERT INTO feedback_history(feedback_id,old_status,new_status,note,operator_role) VALUES(#{feedbackId},#{oldStatus},#{newStatus},#{note},#{operatorRole})")
 int log(@Param("feedbackId") int feedbackId,@Param("oldStatus") String oldStatus,@Param("newStatus") String newStatus,@Param("note") String note,@Param("operatorRole") String operatorRole);
 @Select("SELECT id,old_status AS oldStatus,new_status AS newStatus,note,operator_role AS operatorRole,DATE_FORMAT(created_at,'%Y-%m-%d %H:%i') AS createdAt FROM feedback_history WHERE feedback_id=#{id} ORDER BY id ASC")
 List<Map<String,Object>> history(@Param("id") int id);
 @Select("SELECT COUNT(*) FROM community_feedback") int total();
 @Select("SELECT COUNT(*) FROM community_feedback WHERE status NOT IN ('RESOLVED','CLOSED')") int pending();
}
