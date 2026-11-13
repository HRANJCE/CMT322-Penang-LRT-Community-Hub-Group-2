package com.example.service;

import cn.hutool.core.util.ObjectUtil;
import com.example.common.Constants;
import com.example.common.enums.ResultCodeEnum;
import com.example.common.enums.RoleEnum;
import com.example.entity.Account;
import com.example.entity.Admin;
import com.example.exception.CustomException;
import com.example.mapper.AdminMapper;
import com.example.utils.TokenUtils;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import java.util.List;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * 业务层方法
 */
@Service
public class AdminService {
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    private boolean matches(String raw, String stored) {
        return stored != null && (stored.startsWith("$2") ? encoder.matches(raw, stored) : stored.equals(raw));
    }

    @Resource
    private AdminMapper adminMapper;

    public void add(Admin admin) {
        Admin dbAdmin = adminMapper.selectByUsername(admin.getUsername());
        if (ObjectUtil.isNotNull(dbAdmin)) {
            throw new CustomException(ResultCodeEnum.USER_EXIST_ERROR);
        }
        if (ObjectUtil.isEmpty(admin.getPassword())) {
            throw new CustomException("400", "Password is required for a new administrator");
        }
        if (ObjectUtil.isEmpty(admin.getName())) {
            admin.setName(admin.getUsername());
        }
        if (!"STAFF".equals(admin.getRole())) {
            admin.setRole(RoleEnum.ADMIN.name());
        }
        if (admin.getEmail() == null || !admin.getEmail().trim().matches("^[^@ ]+@[^@ ]+\\.[^@ ]+$") ||
                admin.getEmail().length() > 120 || admin.getPhone() == null ||
                admin.getPhone().length() > 32 ||
                !admin.getPhone().replaceAll("[^0-9]", "").matches("[0-9]{6,20}")) {
            throw new CustomException("400", "Valid email and phone are required");
        }
        if (admin.getPassword().length() < 8) {
            throw new CustomException("400", "Password must contain at least 8 characters");
        }
        admin.setPassword(encoder.encode(admin.getPassword()));
        adminMapper.insert(admin);
    }

    public void updateById(Admin admin) {
        if (admin.getId() == null || adminMapper.selectById(admin.getId()) == null) {
            throw new CustomException("404", "Account not found");
        }
        admin.setPassword(null);
        admin.setRole(null);
        admin.setUsername(null);
        adminMapper.updateById(admin);
    }

    public void deleteById(Integer id) {
        adminMapper.deleteById(id);
    }

    public void deleteBatch(List<Integer> ids) {
        for (Integer id : ids) {
            adminMapper.deleteById(id);
        }
    }

    public Admin selectById(Integer id) {
        return adminMapper.selectById(id);
    }

    public List<Admin> selectAll(Admin admin) {
        return adminMapper.selectAll(admin);
    }

    public PageInfo<Admin> selectPage(Admin admin, Integer pageNum, Integer pageSize) {
        PageHelper.startPage(pageNum, pageSize);
        List<Admin> list = adminMapper.selectAll(admin);
        return PageInfo.of(list);
    }

    /**
     * 登录
     */
    public Admin login(Account account) {
        Admin dbAdmin = adminMapper.selectByUsername(account.getUsername());
        if (ObjectUtil.isNull(dbAdmin)) {
            throw new CustomException(ResultCodeEnum.USER_NOT_EXIST_ERROR);
        }
        if (!matches(account.getPassword(), dbAdmin.getPassword())) {
            throw new CustomException(ResultCodeEnum.USER_ACCOUNT_ERROR);
        }
        // Upgrade the existing template admin's plaintext password after first successful login.
        if (!dbAdmin.getPassword().startsWith("$2")) {
            dbAdmin.setPassword(encoder.encode(account.getPassword()));
            adminMapper.updateById(dbAdmin);
        }
        // 生成token
        String token = TokenUtils.createToken(dbAdmin.getId() + "-" + dbAdmin.getRole(), dbAdmin.getPassword());
        dbAdmin.setToken(token);
        return dbAdmin;
    }

    public void resetPassword(int id, String role, String newPassword) {
        if (newPassword == null || newPassword.length() < 8 || newPassword.length() > 72) {
            throw new CustomException("400", "Invalid new password");
        }
        if (adminMapper.resetPassword(id, role, encoder.encode(newPassword)) != 1) {
            throw new CustomException("404", "Account not found");
        }
    }

    /**
     * 修改密码
     */
    public void updatePassword(Account account) {
        Admin dbAdmin = adminMapper.selectByUsername(account.getUsername());
        if (ObjectUtil.isNull(dbAdmin)) {
            throw new CustomException(ResultCodeEnum.USER_NOT_EXIST_ERROR);
        }
        if (!matches(account.getPassword(), dbAdmin.getPassword())) {
            throw new CustomException(ResultCodeEnum.PARAM_PASSWORD_ERROR);
        }
        if (account.getNewPassword() == null || account.getNewPassword().length() < 8 ||
                account.getNewPassword().length() > 72) {
            throw new CustomException("400", "New password must have at least 8 characters");
        }
        dbAdmin.setPassword(encoder.encode(account.getNewPassword()));
        adminMapper.updateById(dbAdmin);
    }
}
