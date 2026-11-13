package com.example.mapper;

import org.apache.ibatis.annotations.*;
import java.util.Map;

public interface PasswordResetMapper {

    @Select("SELECT COUNT(*) FROM account_password_reset WHERE account_role=#{role} AND "
            + "account_id=#{accountId} AND created_at>DATE_SUB(NOW(), INTERVAL 1 HOUR)")
    int recent(@Param("role") String role, @Param("accountId") int accountId);

    @Update("UPDATE account_password_reset SET used_at=NOW() WHERE account_role=#{role} AND "
            + "account_id=#{accountId} AND used_at IS NULL")
    int revoke(@Param("role") String role, @Param("accountId") int accountId);

    @Insert("INSERT INTO account_password_reset(account_role,account_id,token_hash,expires_at) "
            + "VALUES(#{role},#{accountId},#{tokenHash},DATE_ADD(NOW(), INTERVAL 5 MINUTE))")
    int store(@Param("role") String role, @Param("accountId") int accountId,
            @Param("tokenHash") String tokenHash);

    @Select("SELECT id,account_role AS accountRole,account_id AS accountId FROM "
            + "account_password_reset WHERE token_hash=#{tokenHash} AND used_at IS NULL AND "
            + "expires_at>NOW() FOR UPDATE")
    Map<String, Object> valid(@Param("tokenHash") String tokenHash);

    @Update("UPDATE account_password_reset SET used_at=NOW() WHERE id=#{id} AND used_at IS NULL")
    int consume(@Param("id") long id);
}
