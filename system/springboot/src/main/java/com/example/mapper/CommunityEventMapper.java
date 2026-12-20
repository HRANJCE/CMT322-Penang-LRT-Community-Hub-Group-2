package com.example.mapper;

import org.apache.ibatis.annotations.*;
import java.util.List;
import java.util.Map;

public interface CommunityEventMapper {

    String FILTER = " WHERE (#{status}='' OR status=#{status}) AND (#{keyword}='' OR "
            + "LOCATE(#{keyword},title)>0 OR LOCATE(#{keyword},venue)>0)";

    String ACTIVE_COUNT = "(SELECT COUNT(*) FROM community_event_registration r "
            + "WHERE r.event_id=community_event.id AND r.status='REGISTERED')";
    String EVENT_FIELDS = "id,title,venue,description,DATE_FORMAT(start_time,'%Y-%m-%d %H:%i:%s') AS startTime,"
            + "DATE_FORMAT(end_time,'%Y-%m-%d %H:%i:%s') AS endTime,status,capacity AS capacity,"
            + "DATE_FORMAT(registration_deadline,'%Y-%m-%d %H:%i:%s') AS registrationDeadline,"
            + ACTIVE_COUNT + " AS registeredCount,"
            + "CASE WHEN status='PUBLISHED' AND capacity>" + ACTIVE_COUNT
            + " AND registration_deadline>UTC_TIMESTAMP()+INTERVAL 8 HOUR"
            + " AND start_time>UTC_TIMESTAMP()+INTERVAL 8 HOUR THEN 1 ELSE 0 END AS registrationOpen";

    @Select("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() "
            + "AND ((table_name='community_event' AND column_name IN ('capacity','registration_deadline')) "
            + "OR (table_name='community_event_registration' AND column_name IN "
            + "('id','event_id','user_id','status','registered_at','cancelled_at')))")
    int registrationSchemaColumnCount();

    @Select("SELECT COUNT(*) FROM community_event" + FILTER)
    long count(@Param("status") String status, @Param("keyword") String keyword);

    @Select("SELECT " + EVENT_FIELDS + " FROM community_event"
            + FILTER + " ORDER BY start_time DESC,id DESC LIMIT #{limit} OFFSET #{offset}")
    @Results(id = "eventFields", value = {
            @Result(column = "id", property = "id", javaType = Integer.class, id = true),
            @Result(column = "title", property = "title", javaType = String.class),
            @Result(column = "venue", property = "venue", javaType = String.class),
            @Result(column = "description", property = "description", javaType = String.class),
            @Result(column = "startTime", property = "startTime", javaType = String.class),
            @Result(column = "endTime", property = "endTime", javaType = String.class),
            @Result(column = "status", property = "status", javaType = String.class),
            @Result(column = "capacity", property = "capacity", javaType = Integer.class),
            @Result(column = "registrationDeadline", property = "registrationDeadline", javaType = String.class),
            @Result(column = "registeredCount", property = "registeredCount", javaType = Long.class),
            @Result(column = "registrationOpen", property = "registrationOpen", javaType = Integer.class)
    })
    List<Map<String, Object>> list(@Param("status") String status, @Param("keyword") String keyword,
                                   @Param("limit") int limit, @Param("offset") long offset);

    @Insert("INSERT INTO community_event(title,venue,description,start_time,end_time,status,capacity,registration_deadline) "
            + "VALUES(#{title},#{venue},#{description},#{startTime},#{endTime},#{status},#{capacity},#{registrationDeadline,jdbcType=VARCHAR})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int create(Map<String, Object> row);

    @Select("SELECT id FROM community_event WHERE id=#{id} FOR UPDATE")
    Integer lockById(@Param("id") int id);

    @Update("UPDATE community_event SET title=#{title},venue=#{venue},description=#{description},"
            + "start_time=#{startTime},end_time=#{endTime},status=#{status},capacity=#{capacity},"
            + "registration_deadline=#{registrationDeadline,jdbcType=VARCHAR} WHERE id=#{id}")
    int update(Map<String, Object> row);

    @Select("SELECT " + EVENT_FIELDS + " FROM community_event WHERE id=#{id}")
    @ResultMap("eventFields")
    Map<String, Object> registrationDetails(@Param("id") int id);

    @Select("SELECT COUNT(*) FROM community_event_registration WHERE event_id=#{id} AND status='REGISTERED'")
    int activeCount(@Param("id") int id);

    @Select("SELECT COUNT(*) FROM community_event_registration WHERE event_id=#{id}")
    int registrationCount(@Param("id") int id);

    @Select("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() "
            + "AND table_name='community_event_committee'")
    int committeeTableCount();

    @Select("SELECT COUNT(*) FROM community_event_committee WHERE event_id=#{id}")
    int committeeMemberCount(@Param("id") int id);

    @Delete("DELETE FROM community_event WHERE id=#{id}")
    int delete(@Param("id") int id);
}
