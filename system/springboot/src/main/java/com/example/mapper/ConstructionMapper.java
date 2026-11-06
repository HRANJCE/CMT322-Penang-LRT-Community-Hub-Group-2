package com.example.mapper;
import org.apache.ibatis.annotations.*;
import java.util.List;
import java.util.Map;
public interface ConstructionMapper {
 @Select("SELECT id,title,zone,road_name AS roadName,impact_type AS impactType,DATE_FORMAT(start_time,'%Y-%m-%d %H:%i') AS startTime,DATE_FORMAT(end_time,'%Y-%m-%d %H:%i') AS endTime,status,details,alternate_route AS alternateRoute FROM construction_update WHERE (#{zone}='' OR zone LIKE CONCAT('%',#{zone},'%')) AND (#{keyword}='' OR title LIKE CONCAT('%',#{keyword},'%') OR road_name LIKE CONCAT('%',#{keyword},'%')) ORDER BY start_time DESC, id DESC")
 List<Map<String,Object>> list(@Param("zone") String zone,@Param("keyword") String keyword);
 @Select("SELECT id,title,zone,road_name AS roadName,impact_type AS impactType,DATE_FORMAT(start_time,'%Y-%m-%d %H:%i') AS startTime,DATE_FORMAT(end_time,'%Y-%m-%d %H:%i') AS endTime,status,details,alternate_route AS alternateRoute FROM construction_update WHERE id=#{id}")
 Map<String,Object> byId(@Param("id") int id);
 @Insert("INSERT INTO construction_update(title,zone,road_name,impact_type,start_time,end_time,status,details,alternate_route) VALUES(#{title},#{zone},#{roadName},#{impactType},#{startTime},#{endTime},#{status},#{details},#{alternateRoute})")
 int create(Map<String,Object> row);
 @Update("UPDATE construction_update SET title=#{title},zone=#{zone},road_name=#{roadName},impact_type=#{impactType},start_time=#{startTime},end_time=#{endTime},status=#{status},details=#{details},alternate_route=#{alternateRoute} WHERE id=#{id}")
 int update(Map<String,Object> row);
 @Delete("DELETE FROM construction_update WHERE id=#{id}") int delete(@Param("id") int id);
}
