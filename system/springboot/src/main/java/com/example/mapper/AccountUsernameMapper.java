package com.example.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

public interface AccountUsernameMapper {

    @Insert("INSERT INTO account_username(username, account_type, account_id) "
            + "VALUES(#{username}, #{accountType}, #{accountId})")
    int insert(@Param("username") String username, @Param("accountType") String accountType,
               @Param("accountId") Integer accountId);

    @Delete("DELETE FROM account_username WHERE account_type=#{accountType} AND account_id=#{accountId}")
    int deleteByAccount(@Param("accountType") String accountType, @Param("accountId") Integer accountId);
}
