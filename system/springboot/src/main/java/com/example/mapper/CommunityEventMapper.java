package com.example.mapper;

import org.apache.ibatis.annotations.*;
import java.util.List;
import java.util.Map;

public interface CommunityEventMapper {

    String FILTER = " WHERE (#{status}='' OR status=#{status}) AND (#{keyword}='' OR "
            + "LOCATE(#{keyword},title)>0 OR LOCATE(#{keyword},venue)>0)";

    @Select("SELECT COUNT(*) FROM community_event" + FILTER)
    long count(@Param("status") String status, @Param("keyword") String keyword);

    @Select("SELECT id,title,venue,description,DATE_FORMAT(start_time,'%Y-%m-%d %H:%i:%s') AS startTime,"
            + "DATE_FORMAT(end_time,'%Y-%m-%d %H:%i:%s') AS endTime,status FROM community_event"
            + FILTER + " ORDER BY start_time DESC,id DESC LIMIT #{limit} OFFSET #{offset}")
    List<Map<String, Object>> list(@Param("status") String status, @Param("keyword") String keyword,
                                   @Param("limit") int limit, @Param("offset") long offset);

    @Insert("INSERT INTO community_event(title,venue,description,start_time,end_time,status) "
            + "VALUES(#{title},#{venue},#{description},#{startTime},#{endTime},#{status})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int create(Map<String, Object> row);

    @Select("SELECT id FROM community_event WHERE id=#{id} FOR UPDATE")
    Integer lockById(@Param("id") int id);

    @Update("UPDATE community_event SET title=#{title},venue=#{venue},description=#{description},"
            + "start_time=#{startTime},end_time=#{endTime},status=#{status} WHERE id=#{id}")
    int update(Map<String, Object> row);

    @Delete("DELETE FROM community_event WHERE id=#{id}")
    int delete(@Param("id") int id);
}
