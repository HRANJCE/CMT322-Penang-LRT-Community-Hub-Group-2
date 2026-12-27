package com.example.mapper;

import org.apache.ibatis.annotations.*;
import java.util.List;
import java.util.Map;

public interface ConstructionMapper {

    @Select("SELECT c.id,c.title,c.zone,c.road_name AS roadName,c.impact_type AS impactType,"
            + "DATE_FORMAT(c.start_time,'%Y-%m-%d %H:%i') AS startTime,DATE_FORMAT(c.end_time,"
            + "'%Y-%m-%d %H:%i') AS endTime,c.status,c.details,c.alternate_route AS "
            + "alternateRoute FROM construction_update c WHERE (#{zone}='' OR c.zone LIKE CONCAT"
            + "('%',#{zone},'%') OR EXISTS(SELECT 1 FROM localized_content lc WHERE "
            + "lc.resource_type='construction' AND lc.resource_id=c.id AND lc.locale=#{lang} AND"
            + " lc.field_name='zone' AND lc.value_text LIKE CONCAT('%',#{zone},'%'))) AND ("
            + "#{keyword}='' OR c.title LIKE CONCAT('%',#{keyword},'%') OR c.road_name LIKE "
            + "CONCAT('%',#{keyword},'%') OR EXISTS(SELECT 1 FROM localized_content lc WHERE "
            + "lc.resource_type='construction' AND lc.resource_id=c.id AND lc.locale=#{lang} AND"
            + " lc.field_name IN ('title','roadName') AND lc.value_text LIKE CONCAT('%',"
            + "#{keyword},'%'))) ORDER BY c.start_time DESC, c.id DESC")
    List<Map<String, Object>> list(@Param("zone") String zone, @Param("keyword") String keyword,
            @Param("lang") String lang);

    @Select("SELECT id,title,zone,road_name AS roadName,impact_type AS impactType,DATE_FORMAT("
            + "start_time,'%Y-%m-%d %H:%i') AS startTime,DATE_FORMAT(end_time,'%Y-%m-%d %H:%i'"
            + ") AS endTime,status,details,alternate_route AS alternateRoute FROM "
            + "construction_update WHERE id=#{id}")
    Map<String, Object> byId(@Param("id") int id);

    @Select("SELECT title,zone,road_name AS roadName,details,alternate_route AS alternateRoute FROM construction_update WHERE id=#{id} FOR UPDATE")
    Map<String,Object> lock(@Param("id") int id);

    @Insert("INSERT INTO construction_update(title,zone,road_name,impact_type,start_time,"
            + "end_time,status,details,alternate_route) VALUES(#{title},#{zone},#{roadName},"
            + "#{impactType},#{startTime},#{endTime},#{status},#{details},#{alternateRoute})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int create(Map<String, Object> row);

    @Update("UPDATE construction_update SET title=#{title},zone=#{zone},road_name=#{roadName},"
            + "impact_type=#{impactType},start_time=#{startTime},end_time=#{endTime},"
            + "status=#{status},details=#{details},alternate_route=#{alternateRoute} WHERE "
            + "id=#{id}")
    int update(Map<String, Object> row);

    @Delete("DELETE FROM construction_update WHERE id=#{id}")
    int delete(@Param("id") int id);
}
