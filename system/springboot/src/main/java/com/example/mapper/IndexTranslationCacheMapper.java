package com.example.mapper;

import org.apache.ibatis.annotations.*;

public interface IndexTranslationCacheMapper {

    @Select("SELECT translated_text FROM index_translation_cache WHERE source_hash = #{hash} AND"
            + " source_locale = #{source} AND target_locale = #{target}")
    String find(@Param("hash") String hash, @Param("source") String source, @Param("target") String target);

    @Insert("INSERT INTO index_translation_cache (source_hash,source_locale,target_locale,"
            + "translated_text) VALUES (#{hash},#{source},#{target},#{translation}) ON DUPLICATE "
            + "KEY UPDATE translated_text = VALUES(translated_text)")
    int save(@Param("hash") String hash, @Param("source") String source, @Param("target") String target,
            @Param("translation") String translation);
}
