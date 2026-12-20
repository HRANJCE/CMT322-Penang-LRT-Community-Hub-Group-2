package com.example.mapper;

import org.apache.ibatis.annotations.*;

import java.util.List;
import java.util.Map;

public interface EventLogisticsMapper {

    String EVENT_FILTER = " WHERE (#{keyword}='' OR LOCATE(#{keyword},e.title)>0 "
            + "OR LOCATE(#{keyword},e.venue)>0) AND (#{admin}=TRUE OR EXISTS "
            + "(SELECT 1 FROM community_event_committee c WHERE c.event_id=e.id AND c.staff_id=#{viewerId}))";
    String TASK_SCOPE = " WHERE t.event_id=#{eventId} AND (#{admin}=TRUE OR t.staff_id=#{viewerId})";

    @Select("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND "
            + "((table_name='community_event_committee' AND column_name IN ('event_id','staff_id','duty','created_at')) "
            + "OR (table_name='community_event_task' AND column_name IN "
            + "('id','event_id','staff_id','title','category','description','due_time','status','created_at','updated_at')))")
    int schemaColumnCount();

    @Select("SELECT COUNT(*) FROM community_event e" + EVENT_FILTER)
    long countEvents(@Param("keyword") String keyword, @Param("admin") boolean admin,
                     @Param("viewerId") int viewerId);

    @Select("SELECT e.id,e.title,e.venue,e.status,DATE_FORMAT(e.start_time,'%Y-%m-%d %H:%i:%s') AS startTime "
            + "FROM community_event e" + EVENT_FILTER + " ORDER BY e.start_time DESC,e.id DESC LIMIT #{limit} OFFSET #{offset}")
    List<Map<String, Object>> events(@Param("keyword") String keyword, @Param("admin") boolean admin,
                                     @Param("viewerId") int viewerId, @Param("limit") int limit,
                                     @Param("offset") long offset);

    @Select("SELECT id,title,venue,status,DATE_FORMAT(start_time,'%Y-%m-%d %H:%i:%s') AS startTime "
            + "FROM community_event WHERE id=#{eventId}")
    Map<String, Object> event(@Param("eventId") int eventId);

    @Select("SELECT id FROM community_event WHERE id=#{eventId} FOR UPDATE")
    Integer lockEvent(@Param("eventId") int eventId);

    @Select("SELECT id,username,name FROM staff WHERE role='STAFF' ORDER BY name,id")
    List<Map<String, Object>> staffOptions();

    @Select("SELECT COUNT(*) FROM staff WHERE id=#{staffId} AND role='STAFF'")
    int staffCount(@Param("staffId") int staffId);

    @Select("SELECT COUNT(*) FROM community_event_committee WHERE event_id=#{eventId} AND staff_id=#{staffId}")
    int memberCount(@Param("eventId") int eventId, @Param("staffId") int staffId);

    @Select("SELECT c.staff_id AS staffId,c.duty,s.username,s.name FROM community_event_committee c "
            + "JOIN staff s ON s.id=c.staff_id WHERE c.event_id=#{eventId} "
            + "AND (#{admin}=TRUE OR c.staff_id=#{viewerId}) ORDER BY s.name,s.id")
    List<Map<String, Object>> members(@Param("eventId") int eventId, @Param("admin") boolean admin,
                                      @Param("viewerId") int viewerId);

    @Insert("INSERT INTO community_event_committee(event_id,staff_id,duty) VALUES(#{eventId},#{staffId},#{duty})")
    int addMember(@Param("eventId") int eventId, @Param("staffId") int staffId, @Param("duty") String duty);

    @Update("UPDATE community_event_committee SET duty=#{duty} WHERE event_id=#{eventId} AND staff_id=#{staffId}")
    int updateMember(@Param("eventId") int eventId, @Param("staffId") int staffId, @Param("duty") String duty);

    @Select("SELECT COUNT(*) FROM community_event_task WHERE event_id=#{eventId} AND staff_id=#{staffId}")
    int memberTaskCount(@Param("eventId") int eventId, @Param("staffId") int staffId);

    @Delete("DELETE FROM community_event_committee WHERE event_id=#{eventId} AND staff_id=#{staffId}")
    int removeMember(@Param("eventId") int eventId, @Param("staffId") int staffId);

    @Select("SELECT COUNT(*) FROM community_event_task t" + TASK_SCOPE + " AND (#{status}='' OR t.status=#{status})")
    long countTasks(@Param("eventId") int eventId, @Param("admin") boolean admin,
                    @Param("viewerId") int viewerId, @Param("status") String status);

    @Select("SELECT t.status,COUNT(*) AS total FROM community_event_task t" + TASK_SCOPE + " GROUP BY t.status")
    List<Map<String, Object>> taskCounts(@Param("eventId") int eventId, @Param("admin") boolean admin,
                                         @Param("viewerId") int viewerId);

    @Select("SELECT t.id,t.event_id AS eventId,t.staff_id AS staffId,s.name AS staffName,s.username AS staffUsername,"
            + "t.title,t.category,t.description,t.status,DATE_FORMAT(t.due_time,'%Y-%m-%d %H:%i:%s') AS dueTime "
            + "FROM community_event_task t JOIN staff s ON s.id=t.staff_id" + TASK_SCOPE
            + " AND (#{status}='' OR t.status=#{status}) ORDER BY t.due_time,t.id LIMIT #{limit} OFFSET #{offset}")
    List<Map<String, Object>> tasks(@Param("eventId") int eventId, @Param("admin") boolean admin,
                                    @Param("viewerId") int viewerId, @Param("status") String status,
                                    @Param("limit") int limit, @Param("offset") long offset);

    @Select("SELECT id,staff_id AS staffId,status FROM community_event_task WHERE event_id=#{eventId} AND id=#{taskId}")
    Map<String, Object> task(@Param("eventId") int eventId, @Param("taskId") int taskId);

    @Insert("INSERT INTO community_event_task(event_id,staff_id,title,category,description,due_time,status) "
            + "VALUES(#{eventId},#{staffId},#{title},#{category},#{description},#{dueTime},'PENDING')")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int addTask(Map<String, Object> row);

    @Update("UPDATE community_event_task SET staff_id=#{staffId},title=#{title},category=#{category},"
            + "description=#{description},due_time=#{dueTime} WHERE event_id=#{eventId} AND id=#{id}")
    int updateTask(Map<String, Object> row);

    @Update("UPDATE community_event_task SET status=#{status} WHERE event_id=#{eventId} AND id=#{taskId} "
            + "AND (#{admin}=TRUE OR staff_id=#{viewerId})")
    int updateStatus(@Param("eventId") int eventId, @Param("taskId") int taskId, @Param("status") String status,
                     @Param("admin") boolean admin, @Param("viewerId") int viewerId);

    @Delete("DELETE FROM community_event_task WHERE event_id=#{eventId} AND id=#{taskId}")
    int removeTask(@Param("eventId") int eventId, @Param("taskId") int taskId);
}
