package com.example.mapper;
import org.apache.ibatis.annotations.*;
import java.util.Map;
public interface CommunityUserMapper {
    @Select("SELECT id, username, password, name, stakeholder_type AS stakeholderType, role, email, phone FROM community_user WHERE username=#{username}")
    Map<String,Object> findByUsername(@Param("username") String username);
    @Select("SELECT id, username, password, name, stakeholder_type AS stakeholderType, role, email, phone FROM community_user WHERE id=#{id}")
    Map<String,Object> findById(@Param("id") int id);
    @Insert("INSERT INTO community_user(username,password,name,stakeholder_type,role,email) VALUES(#{username},#{password},#{name},#{stakeholderType},'USER',#{email})")
    @Options(useGeneratedKeys=true,keyProperty="id")
    int create(Map<String,Object> user);
}
