package com.example.mapper;

import org.apache.ibatis.annotations.*;
import java.util.List;
import java.util.Map;

public interface EventAttendanceMapper {
    String NOW = "UTC_TIMESTAMP()+INTERVAL 8 HOUR";
    String EVENT_ELIGIBLE = "(#{admin}=TRUE OR EXISTS (SELECT 1 FROM community_event_committee c"
            + " WHERE c.event_id=e.id AND c.staff_id=#{viewerId}))";
    String RECEIPT = "r.id AS registrationId,r.event_id AS eventId,u.name,u.username,"
            + "DATE_FORMAT(a.checked_in_at,'%Y-%m-%d %H:%i:%s') AS checkedInAt,"
            + "a.checked_in_by_role AS checkedInByRole,a.checked_in_by AS checkedInBy";
    String JOIN = " FROM community_event_registration r JOIN community_user u ON u.id=r.user_id"
            + " LEFT JOIN community_event_attendance a ON a.registration_id=r.id";

    @Select("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE()"
            + " AND table_name='community_event_attendance' AND column_name IN"
            + " ('registration_id','pass_token','issued_at','checked_in_at','checked_in_by_role','checked_in_by')")
    int schemaColumns();

    @Select("SELECT id FROM community_event_registration WHERE event_id=#{eventId}"
            + " AND user_id=#{userId} AND status='REGISTERED' FOR UPDATE")
    Integer activeRegistration(@Param("eventId") int eventId,@Param("userId") int userId);

    @Select("SELECT COUNT(*) FROM community_event_registration r JOIN community_event_attendance a"
            + " ON a.registration_id=r.id WHERE r.event_id=#{eventId} AND r.user_id=#{userId}"
            + " AND a.checked_in_at IS NOT NULL")
    int hasCheckedIn(@Param("eventId") int eventId,@Param("userId") int userId);

    @Select("SELECT pass_token FROM community_event_attendance WHERE registration_id=#{id}")
    String existingToken(@Param("id") int id);

    @Insert("INSERT INTO community_event_attendance(registration_id,pass_token,issued_at)"
            + " VALUES(#{id},#{token}," + NOW + ")")
    int insertPass(@Param("id") int id,@Param("token") String token);

    @Delete("DELETE a FROM community_event_attendance a JOIN community_event_registration r"
            + " ON r.id=a.registration_id WHERE r.event_id=#{eventId} AND r.user_id=#{userId}"
            + " AND a.checked_in_at IS NULL")
    int revoke(@Param("eventId") int eventId,@Param("userId") int userId);

    @Select("SELECT " + RECEIPT + JOIN + " WHERE r.id=#{id}")
    Map<String,Object> receipt(@Param("id") int id);

    @Select("SELECT r.id FROM community_event_registration r JOIN community_event_attendance a"
            + " ON a.registration_id=r.id WHERE r.event_id=#{eventId} AND r.status='REGISTERED'"
            + " AND a.pass_token=#{token} FOR UPDATE")
    Integer match(@Param("eventId") int eventId,@Param("token") String token);

    @Update("UPDATE community_event_attendance SET checked_in_at=" + NOW
            + ",checked_in_by_role=#{role},checked_in_by=#{actor} WHERE registration_id=#{id}"
            + " AND checked_in_at IS NULL")
    int checkIn(@Param("id") int id,@Param("role") String role,@Param("actor") int actor);

    @Select("SELECT COUNT(*) FROM community_event_committee WHERE event_id=#{eventId} AND staff_id=#{viewerId}")
    int assigned(@Param("eventId") int eventId,@Param("viewerId") int viewerId);

    @Select("SELECT e.id,e.title,e.status,DATE_FORMAT(e.start_time,'%Y-%m-%d %H:%i:%s') AS startTime,"
            + "DATE_FORMAT(e.end_time,'%Y-%m-%d %H:%i:%s') AS endTime,"
            + "CASE WHEN e.status='PUBLISHED' AND " + NOW + ">=e.start_time AND " + NOW
            + "<e.end_time THEN 1 ELSE 0 END AS checkInOpen FROM community_event e"
            + " WHERE e.status IN ('PUBLISHED','CANCELLED') AND " + EVENT_ELIGIBLE
            + " AND (#{keyword}='' OR LOCATE(#{keyword},e.title)>0 OR LOCATE(#{keyword},e.venue)>0)"
            + " ORDER BY checkInOpen DESC,e.start_time DESC,e.id DESC LIMIT #{limit} OFFSET #{offset}")
    List<Map<String,Object>> events(@Param("admin") boolean admin,@Param("viewerId") int viewerId,
                                     @Param("keyword") String keyword,@Param("limit") int limit,@Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM community_event e WHERE e.status IN ('PUBLISHED','CANCELLED') AND "
            + EVENT_ELIGIBLE + " AND (#{keyword}='' OR LOCATE(#{keyword},e.title)>0 OR LOCATE(#{keyword},e.venue)>0)")
    long eventCount(@Param("admin") boolean admin,@Param("viewerId") int viewerId,@Param("keyword") String keyword);

    @Select("SELECT " + RECEIPT + ",r.status AS registrationStatus,"
            + "DATE_FORMAT(r.registered_at,'%Y-%m-%d %H:%i:%s') AS registeredAt" + JOIN
            + " WHERE r.event_id=#{eventId} ORDER BY (a.checked_in_at IS NULL),a.checked_in_at DESC,r.id"
            + " LIMIT #{limit} OFFSET #{offset}")
    List<Map<String,Object>> roster(@Param("eventId") int eventId,@Param("limit") int limit,@Param("offset") long offset);

    @Select("SELECT COUNT(*) AS total,COALESCE(SUM(r.status='REGISTERED'),0) AS registeredCount,"
            + "COALESCE(SUM(a.checked_in_at IS NOT NULL),0) AS checkedInCount,"
            + "COALESCE(SUM(r.status='CANCELLED'),0) AS cancelledCount FROM community_event_registration r"
            + " LEFT JOIN community_event_attendance a ON a.registration_id=r.id WHERE r.event_id=#{eventId}")
    Map<String,Object> counts(@Param("eventId") int eventId);
}
