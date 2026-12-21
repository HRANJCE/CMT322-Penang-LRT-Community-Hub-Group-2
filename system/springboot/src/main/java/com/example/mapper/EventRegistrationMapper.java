package com.example.mapper;

import org.apache.ibatis.annotations.*;
import java.util.List;
import java.util.Map;

public interface EventRegistrationMapper {

    String MALAYSIA_NOW = "UTC_TIMESTAMP()+INTERVAL 8 HOUR";
    String REGISTRATION_FIELDS = "r.id,r.event_id AS eventId,r.status AS registrationStatus,"
            + "DATE_FORMAT(r.registered_at,'%Y-%m-%d %H:%i:%s') AS registeredAt,"
            + "DATE_FORMAT(r.cancelled_at,'%Y-%m-%d %H:%i:%s') AS cancelledAt,DATE_FORMAT(a.checked_in_at,'%Y-%m-%d %H:%i:%s') AS checkedInAt";

    @Select("SELECT status FROM community_event_registration WHERE event_id=#{eventId} AND user_id=#{userId}")
    String status(@Param("eventId") int eventId, @Param("userId") int userId);

    @Select({"<script>",
            "SELECT r.event_id AS eventId,r.status AS registrationStatus,",
            "DATE_FORMAT(a.checked_in_at,'%Y-%m-%d %H:%i:%s') AS checkedInAt",
            "FROM community_event_registration r LEFT JOIN community_event_attendance a ON a.registration_id=r.id",
            "WHERE r.user_id=#{userId} AND r.event_id IN",
            "<foreach collection='eventIds' item='eventId' open='(' separator=',' close=')'>#{eventId}</foreach>",
            "</script>"})
    List<Map<String,Object>> personalStatus(@Param("userId") int userId, @Param("eventIds") List<Integer> eventIds);

    @Insert("INSERT INTO community_event_registration(event_id,user_id,status,registered_at) "
            + "VALUES(#{eventId},#{userId},'REGISTERED'," + MALAYSIA_NOW + ")")
    int create(@Param("eventId") int eventId, @Param("userId") int userId);

    @Update("UPDATE community_event_registration SET status='REGISTERED',registered_at="
            + MALAYSIA_NOW + ",cancelled_at=NULL WHERE event_id=#{eventId} AND user_id=#{userId} AND status='CANCELLED'")
    int reactivate(@Param("eventId") int eventId, @Param("userId") int userId);

    @Update("UPDATE community_event_registration SET status='CANCELLED',cancelled_at="
            + MALAYSIA_NOW + " WHERE event_id=#{eventId} AND user_id=#{userId} AND status='REGISTERED'")
    int cancel(@Param("eventId") int eventId, @Param("userId") int userId);

    @Select("SELECT COUNT(*) FROM community_event_registration WHERE user_id=#{userId}")
    long countMine(@Param("userId") int userId);

    @Select("SELECT " + REGISTRATION_FIELDS + ",e.title,e.venue,e.status AS eventStatus,"
            + "DATE_FORMAT(e.start_time,'%Y-%m-%d %H:%i:%s') AS startTime,"
            + "DATE_FORMAT(e.end_time,'%Y-%m-%d %H:%i:%s') AS endTime,"
            + "CASE WHEN r.status='REGISTERED' AND a.checked_in_at IS NULL AND e.start_time>" + MALAYSIA_NOW
            + " THEN 1 ELSE 0 END AS canCancel "
            + "FROM community_event_registration r JOIN community_event e ON e.id=r.event_id LEFT JOIN community_event_attendance a ON a.registration_id=r.id "
            + "WHERE r.user_id=#{userId} ORDER BY r.registered_at DESC,r.id DESC LIMIT #{limit} OFFSET #{offset}")
    List<Map<String, Object>> mine(@Param("userId") int userId, @Param("limit") int limit, @Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM community_event_registration WHERE event_id=#{eventId}")
    long countRoster(@Param("eventId") int eventId);

    @Select("SELECT " + REGISTRATION_FIELDS + ",u.id AS userId,u.username,u.name "
            + "FROM community_event_registration r JOIN community_user u ON u.id=r.user_id LEFT JOIN community_event_attendance a ON a.registration_id=r.id "
            + "WHERE r.event_id=#{eventId} ORDER BY r.status DESC,r.registered_at,r.id LIMIT #{limit} OFFSET #{offset}")
    List<Map<String, Object>> roster(@Param("eventId") int eventId, @Param("limit") int limit, @Param("offset") long offset);
}
