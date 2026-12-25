package com.example.mapper;

import com.example.entity.Admin;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.annotations.Param;
import java.util.List;

public interface StaffMapper {

    int insert(Admin admin);

    void updateById(Admin admin);

    void deleteById(Integer id);

    @Select("select * from `staff` where id = #{id} AND role='STAFF'")
    Admin selectById(Integer id);

    @Select("SELECT * FROM `staff` WHERE id=#{id} AND role='STAFF' FOR UPDATE")
    Admin selectByIdForUpdate(@Param("id") int id);

    @Select("select * from `staff` where username = #{username} AND role='STAFF'")
    Admin selectByUsername(String username);

    @Select("SELECT * FROM `staff` WHERE id=#{id} AND role=#{role}")
    Admin selectByIdAndRole(@Param("id") int id, @Param("role") String role);

    @Select("SELECT COUNT(*) FROM community_feedback WHERE assigned_staff_id=#{id} "
            + "AND status NOT IN ('RESOLVED','CLOSED')")
    int activeCaseCount(@Param("id") int id);

    @Select("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() "
            + "AND table_name='community_event_committee'")
    int committeeTableCount();

    @Select("SELECT COUNT(*) FROM community_event_committee WHERE staff_id=#{id}")
    int committeeAssignmentCount(@Param("id") int id);

    @Delete("DELETE FROM `staff` WHERE id=#{id} AND role=#{role}")
    int deleteByIdAndRole(@Param("id") int id, @Param("role") String role);

    int updateManaged(@Param("row") Admin row, @Param("role") String role);

    List<Admin> selectAll(Admin admin);

    @Update("UPDATE `staff` SET password=#{password} WHERE id=#{id} AND role='STAFF' AND role=#{role}")
    int resetPassword(@Param("id") int id, @Param("role") String role, @Param("password") String password);
}
