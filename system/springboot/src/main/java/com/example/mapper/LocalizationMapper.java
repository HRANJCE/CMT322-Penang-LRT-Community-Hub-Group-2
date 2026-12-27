package com.example.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.*;

public interface LocalizationMapper {

    @Select("SELECT locale, field_name AS fieldName, value_text AS valueText FROM "
            + "localized_content WHERE resource_type=#{type} AND resource_id=#{id}")
    List<Map<String, Object>> entries(@Param("type") String type, @Param("id") int id);

    @Insert("INSERT INTO localized_content(resource_type,resource_id,locale,field_name,"
            + "value_text) VALUES(#{type},#{id},#{locale},#{field},#{text}) ON DUPLICATE KEY "
            + "UPDATE value_text=VALUES(value_text)")
    int upsert(@Param("type") String type, @Param("id") int id, @Param("locale") String locale,
            @Param("field") String field, @Param("text") String text);

    @Delete("DELETE FROM localized_content WHERE resource_type=#{type} AND resource_id=#{id} AND"
            + " locale=#{locale} AND field_name=#{field}")
    int remove(@Param("type") String type, @Param("id") int id, @Param("locale") String locale,
            @Param("field") String field);

    @Delete("DELETE FROM localized_content WHERE resource_type=#{type} AND resource_id=#{id} AND field_name=#{field}")
    int clearField(@Param("type") String type,@Param("id") int id,@Param("field") String field);

    @Delete("DELETE FROM localized_content WHERE resource_type=#{type} AND resource_id=#{id}")
    int clear(@Param("type") String type, @Param("id") int id);
}
