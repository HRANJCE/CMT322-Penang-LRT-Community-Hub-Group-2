package com.example.mapper;

import org.apache.ibatis.annotations.*;
import java.util.Map;

public interface CommunityUserMapper {

    @Select("SELECT id, username, password, name, stakeholder_type AS stakeholderType, role, "
            + "email, phone, avatar FROM community_user WHERE username=#{username}")
    Map<String, Object> findByUsername(@Param("username") String username);

    @Select("SELECT id, username, password, name, stakeholder_type AS stakeholderType, role, "
            + "email, phone, avatar FROM community_user WHERE id=#{id}")
    Map<String, Object> findById(@Param("id") int id);

    @Select("SELECT id, role, password, email, username FROM community_user WHERE id=#{id} FOR UPDATE")
    Map<String, Object> findByIdForUpdate(@Param("id") int id);

    @Insert("INSERT INTO community_user(username,password,name,stakeholder_type,role,email,phone"
            + ") VALUES(#{username},#{password},#{name},#{stakeholderType},'USER',#{email},"
            + "#{phone})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int create(Map<String, Object> user);

    @Update("UPDATE community_user SET name=#{name},phone=#{phone},email=#{email},"
            + "avatar=#{avatar} WHERE id=#{id}")
    int updateProfile(@Param("id") int id, @Param("name") String name, @Param("phone") String phone,
            @Param("email") String email, @Param("avatar") String avatar);

    @Update("UPDATE community_user SET password=#{password} WHERE id=#{id}")
    int setPassword(@Param("id") int id, @Param("password") String password);
}
