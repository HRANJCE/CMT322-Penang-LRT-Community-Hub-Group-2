package com.example.mapper;

import com.example.entity.Admin;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.annotations.Param;
import java.util.List;

public interface AdminMapper {

    int insert(Admin admin);

    void updateById(Admin admin);

    void deleteById(Integer id);

    @Select("select * from `admin` where id = #{id} AND role='ADMIN'")
    Admin selectById(Integer id);

    @Select("SELECT * FROM `admin` WHERE id=#{id} AND role='ADMIN' FOR UPDATE")
    Admin selectByIdForUpdate(@Param("id") int id);

    @Select("select * from `admin` where username = #{username} AND role='ADMIN'")
    Admin selectByUsername(String username);

    @Select("SELECT * FROM `admin` WHERE id=#{id} AND role=#{role}")
    Admin selectByIdAndRole(@Param("id") int id, @Param("role") String role);

    @Delete("DELETE FROM `admin` WHERE id=#{id} AND role=#{role}")
    int deleteByIdAndRole(@Param("id") int id, @Param("role") String role);

    int updateManaged(@Param("row") Admin row, @Param("role") String role);

    List<Admin> selectAll(Admin admin);

    @Update("UPDATE `admin` SET password=#{password} WHERE id=#{id} AND role='ADMIN' AND role=#{role}")
    int resetPassword(@Param("id") int id, @Param("role") String role, @Param("password") String password);
}
