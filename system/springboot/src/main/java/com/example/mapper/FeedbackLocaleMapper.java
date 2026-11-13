package com.example.mapper;

import org.apache.ibatis.annotations.*;

public interface FeedbackLocaleMapper {

    @Insert("INSERT INTO feedback_locale(feedback_id,author_locale) VALUES(#{id},#{locale}) ON "
            + "DUPLICATE KEY UPDATE author_locale=VALUES(author_locale)")
    int author(@Param("id") int id, @Param("locale") String locale);

    @Insert("INSERT INTO feedback_locale(feedback_id,author_locale,reply_locale) VALUES(#{id},"
            + "'en',#{locale}) ON DUPLICATE KEY UPDATE reply_locale=VALUES(reply_locale)")
    int reply(@Param("id") int id, @Param("locale") String locale);

    @Insert("INSERT INTO feedback_history_locale(history_id,note_locale) VALUES(#{id},#{locale})"
            + " ON DUPLICATE KEY UPDATE note_locale=VALUES(note_locale)")
    int history(@Param("id") int id, @Param("locale") String locale);
}
