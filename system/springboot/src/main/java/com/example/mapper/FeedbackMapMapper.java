package com.example.mapper;

import org.apache.ibatis.annotations.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface FeedbackMapMapper {

    @Select("SELECT f.id, f.title, f.location, COALESCE(fl.author_locale,'en') AS contentLang "
            + "FROM feedback_map_pin p JOIN community_feedback f ON f.id=p.feedback_id LEFT JOIN "
            + "feedback_locale fl ON fl.feedback_id=f.id WHERE p.show_on_map=1 AND f.publication_status='APPROVED' AND f.id=#{id}")
    Map<String, Object> publicPinById(@Param("id") int id);

    @Insert("INSERT INTO feedback_map_pin(feedback_id,latitude,longitude,show_on_map) VALUES("
            + "#{feedbackId},#{latitude},#{longitude},#{showOnMap})")
    int create(@Param("feedbackId") int feedbackId, @Param("latitude") BigDecimal latitude,
            @Param("longitude") BigDecimal longitude, @Param("showOnMap") boolean showOnMap);

    @Select("SELECT f.id, f.title, f.category, f.location, f.status, p.latitude, p.longitude, "
            + "COALESCE(fl.author_locale,'en') AS contentLang FROM feedback_map_pin p JOIN "
            + "community_feedback f ON f.id=p.feedback_id LEFT JOIN feedback_locale fl ON "
            + "fl.feedback_id=f.id WHERE p.show_on_map=1 AND f.publication_status='APPROVED' ORDER BY f.id DESC LIMIT 300")
    List<Map<String, Object>> publicPins();
}
