package com.example.mapper;

import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface EventAnalyticsMapper {

    // Aggregate each child table separately to avoid multiplying registrations and tasks.
    String EVENT_DATA = " FROM community_event e"
            + " LEFT JOIN (SELECT reg.event_id,"
            + " SUM(CASE WHEN reg.status='REGISTERED' THEN 1 ELSE 0 END) AS registeredCount,"
            + " SUM(CASE WHEN reg.status='CANCELLED' THEN 1 ELSE 0 END) AS cancelledCount,"
            + " SUM(CASE WHEN a.checked_in_at IS NOT NULL THEN 1 ELSE 0 END) AS checkedInCount"
            + " FROM community_event_registration reg LEFT JOIN community_event_attendance a ON a.registration_id=reg.id GROUP BY reg.event_id) r ON r.event_id=e.id"
            + " LEFT JOIN (SELECT event_id,COUNT(*) AS committeeCount FROM community_event_committee"
            + " WHERE (#{admin}=TRUE OR staff_id=#{viewerId}) GROUP BY event_id) c ON c.event_id=e.id"
            + " LEFT JOIN (SELECT event_id,COUNT(*) AS taskCount,"
            + " SUM(CASE WHEN status='PENDING' THEN 1 ELSE 0 END) AS pendingCount,"
            + " SUM(CASE WHEN status='IN_PROGRESS' THEN 1 ELSE 0 END) AS inProgressCount,"
            + " SUM(CASE WHEN status='COMPLETED' THEN 1 ELSE 0 END) AS completedCount"
            + " FROM community_event_task WHERE (#{admin}=TRUE OR staff_id=#{viewerId})"
            + " GROUP BY event_id) t ON t.event_id=e.id"
            + " WHERE (#{admin}=TRUE OR c.committeeCount>0)"
            + " AND (#{status}='' OR e.status=#{status})"
            + " AND (#{keyword}='' OR LOCATE(#{keyword},e.title)>0 OR LOCATE(#{keyword},e.venue)>0)"
            + " AND (#{fromTime,jdbcType=VARCHAR} IS NULL OR e.start_time>=#{fromTime,jdbcType=VARCHAR})"
            + " AND (#{toTime,jdbcType=VARCHAR} IS NULL OR e.start_time<=#{toTime,jdbcType=VARCHAR})";

    @Select("SELECT COUNT(*) AS totalEvents,"
            + " COALESCE(SUM(CASE WHEN e.status='DRAFT' THEN 1 ELSE 0 END),0) AS draftEvents,"
            + " COALESCE(SUM(CASE WHEN e.status='PUBLISHED' THEN 1 ELSE 0 END),0) AS publishedEvents,"
            + " COALESCE(SUM(CASE WHEN e.status='CANCELLED' THEN 1 ELSE 0 END),0) AS cancelledEvents,"
            + " COALESCE(SUM(e.capacity),0) AS capacity,"
            + " COALESCE(SUM(r.registeredCount),0) AS registeredCount,"
            + " COALESCE(SUM(r.cancelledCount),0) AS cancelledCount,"
            + " COALESCE(SUM(r.checkedInCount),0) AS checkedInCount,"
            + " COALESCE(SUM(c.committeeCount),0) AS committeeCount,"
            + " COALESCE(SUM(t.taskCount),0) AS taskCount,"
            + " COALESCE(SUM(t.pendingCount),0) AS pendingCount,"
            + " COALESCE(SUM(t.inProgressCount),0) AS inProgressCount,"
            + " COALESCE(SUM(t.completedCount),0) AS completedCount" + EVENT_DATA)
    @Results(id = "analyticsSummary", value = {
            @Result(column = "totalEvents", property = "totalEvents", javaType = Long.class),
            @Result(column = "draftEvents", property = "draftEvents", javaType = Long.class),
            @Result(column = "publishedEvents", property = "publishedEvents", javaType = Long.class),
            @Result(column = "cancelledEvents", property = "cancelledEvents", javaType = Long.class),
            @Result(column = "capacity", property = "capacity", javaType = Long.class),
            @Result(column = "registeredCount", property = "registeredCount", javaType = Long.class),
            @Result(column = "cancelledCount", property = "cancelledCount", javaType = Long.class),
            @Result(column = "checkedInCount", property = "checkedInCount", javaType = Long.class),
            @Result(column = "committeeCount", property = "committeeCount", javaType = Long.class),
            @Result(column = "taskCount", property = "taskCount", javaType = Long.class),
            @Result(column = "pendingCount", property = "pendingCount", javaType = Long.class),
            @Result(column = "inProgressCount", property = "inProgressCount", javaType = Long.class),
            @Result(column = "completedCount", property = "completedCount", javaType = Long.class)
    })
    Map<String, Object> summary(Map<String, Object> filters);

    @Select("SELECT e.id,e.title,e.venue,e.status,"
            + " DATE_FORMAT(e.start_time,'%Y-%m-%d %H:%i:%s') AS startTime,"
            + " DATE_FORMAT(e.end_time,'%Y-%m-%d %H:%i:%s') AS endTime,e.capacity,"
            + " COALESCE(r.registeredCount,0) AS registeredCount,"
            + " COALESCE(r.cancelledCount,0) AS cancelledCount,"
            + " COALESCE(r.checkedInCount,0) AS checkedInCount,"
            + " COALESCE(c.committeeCount,0) AS committeeCount,"
            + " COALESCE(t.taskCount,0) AS taskCount,"
            + " COALESCE(t.pendingCount,0) AS pendingCount,"
            + " COALESCE(t.inProgressCount,0) AS inProgressCount,"
            + " COALESCE(t.completedCount,0) AS completedCount"
            + EVENT_DATA + " ORDER BY e.start_time DESC,e.id DESC LIMIT #{limit} OFFSET #{offset}")
    @Results(id = "analyticsEvent", value = {
            @Result(column = "id", property = "id", javaType = Integer.class, id = true),
            @Result(column = "title", property = "title", javaType = String.class),
            @Result(column = "venue", property = "venue", javaType = String.class),
            @Result(column = "status", property = "status", javaType = String.class),
            @Result(column = "startTime", property = "startTime", javaType = String.class),
            @Result(column = "endTime", property = "endTime", javaType = String.class),
            @Result(column = "capacity", property = "capacity", javaType = Long.class),
            @Result(column = "registeredCount", property = "registeredCount", javaType = Long.class),
            @Result(column = "cancelledCount", property = "cancelledCount", javaType = Long.class),
            @Result(column = "checkedInCount", property = "checkedInCount", javaType = Long.class),
            @Result(column = "committeeCount", property = "committeeCount", javaType = Long.class),
            @Result(column = "taskCount", property = "taskCount", javaType = Long.class),
            @Result(column = "pendingCount", property = "pendingCount", javaType = Long.class),
            @Result(column = "inProgressCount", property = "inProgressCount", javaType = Long.class),
            @Result(column = "completedCount", property = "completedCount", javaType = Long.class)
    })
    List<Map<String, Object>> list(Map<String, Object> filters);
}
