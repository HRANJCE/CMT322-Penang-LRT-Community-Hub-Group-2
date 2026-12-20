package com.example.service;

import cn.hutool.core.util.ObjectUtil;
import com.example.common.enums.ResultCodeEnum;
import com.example.entity.Account;
import com.example.entity.Admin;
import com.example.exception.CustomException;
import com.example.mapper.StaffMapper;
import com.example.utils.TokenUtils;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class StaffService {

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @Resource
    private TokenUtils tokenUtils;

    @Resource
    private StaffMapper staffMapper;

    @Resource
    private AccountUsernameService accountUsernameService;

    private boolean matches(String raw, String stored) {
        return raw != null && stored != null &&
                (stored.startsWith("$2") ? encoder.matches(raw, stored) : stored.equals(raw));
    }

    private void requireManagedRole(String role) {
        if (!"STAFF".equals(role)) {
            throw new CustomException("400", "Invalid account role");
        }
    }

    /**
     * Personal names and account names may contain Unicode (including Chinese),
     * whitespace between words, apostrophes, dashes, and other punctuation.
     * Reject only blank values, invisible control characters, and excessive length.
     */
    private String validText(String raw, int min, int max, String field) {
        if (raw == null || raw.isBlank()) {
            throw new CustomException("400", field + " is required");
        }
        String value = raw.trim();
        int length = value.codePointCount(0, value.length());
        if (length < min || length > max ||
                value.codePoints().anyMatch(Character::isISOControl)) {
            throw new CustomException("400", "Invalid " + field + " length or characters");
        }
        return value;
    }

    private void validateContact(Admin account) {
        String email = account.getEmail() == null ? "" : account.getEmail().trim();
        String phone = account.getPhone() == null ? "" : account.getPhone().trim();

        if (email.length() > 120 ||
                !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$") ||
                phone.length() > 32 ||
                !phone.matches("^[0-9()+.\\s-]{6,32}$") ||
                !phone.replaceAll("\\D", "").matches("[0-9]{6,20}")) {
            throw new CustomException("400", "Valid email and phone are required");
        }
        account.setEmail(email);
        account.setPhone(phone);
    }

    /** Staff records live solely in the staff table. */
    @Transactional
    public void addManaged(Admin account, String managedRole) {
        requireManagedRole(managedRole);
        account.setUsername(validText(account.getUsername(), 1, 80, "username"));
        account.setName(validText(account.getName(), 1, 80, "name"));
        validateContact(account);

        if (account.getPassword() == null ||
                account.getPassword().length() < 8 || account.getPassword().length() > 72) {
            throw new CustomException("400", "Password must be 8-72 characters");
        }
        account.setId(null);
        account.setRole(managedRole);
        account.setPassword(encoder.encode(account.getPassword()));
        if (staffMapper.insert(account) != 1 || account.getId() == null) {
            throw new CustomException("500", "Account could not be created");
        }
        accountUsernameService.claim(account.getUsername(), "STAFF", account.getId());
    }

    /** Used by the account-management pages; profile edits use updateById below. */
    public void updateManaged(Admin account, String managedRole) {
        requireManagedRole(managedRole);
        if (account.getId() == null || account.getId() <= 0 ||
                staffMapper.selectByIdAndRole(account.getId(), managedRole) == null) {
            throw new CustomException("404", "Account not found in this account group");
        }
        account.setName(validText(account.getName(), 1, 80, "name"));
        validateContact(account);

        // Updating an account never changes its login name, password or role.
        account.setUsername(null);
        account.setPassword(null);
        account.setRole(null);
        if (staffMapper.updateManaged(account, managedRole) != 1) {
            throw new CustomException("409", "Account changed. Refresh and try again");
        }
    }

    public Admin selectManagedById(Integer id, String role) {
        requireManagedRole(role);
        return id == null ? null : staffMapper.selectByIdAndRole(id, role);
    }

    public List<Admin> selectManagedAll(Admin query, String role) {
        requireManagedRole(role);
        Admin filter = query == null ? new Admin() : query;
        filter.setRole(role);
        return staffMapper.selectAll(filter);
    }

    public PageInfo<Admin> selectManagedPage(Admin query, int pageNum, int pageSize, String role) {
        requireManagedRole(role);
        Admin filter = query == null ? new Admin() : query;
        filter.setRole(role);
        PageHelper.startPage(Math.max(1, pageNum), Math.max(1, Math.min(pageSize, 100)));
        return PageInfo.of(staffMapper.selectAll(filter));
    }

    @Transactional
    public void deleteManaged(Integer id, String role) {
        requireManagedRole(role);
        if (id != null && staffMapper.activeCaseCount(id) > 0) {
            throw new CustomException("400", "Reassign this staff member's active cases before deletion");
        }
        if (id != null && staffMapper.committeeTableCount() > 0
                && staffMapper.committeeAssignmentCount(id) > 0) {
            throw new CustomException("409", "Remove this staff member from event committees before deletion");
        }
        if (id == null || staffMapper.deleteByIdAndRole(id, role) != 1) {
            throw new CustomException("404", "Account not found in this account group");
        }
        accountUsernameService.release("STAFF", id);
    }

    @Transactional
    public void deleteManagedBatch(List<Integer> ids, String role, Integer currentUserId) {
        requireManagedRole(role);
        if (ids == null || ids.isEmpty() || ids.size() > 100 ||
                new HashSet<>(ids).size() != ids.size() || ids.contains(currentUserId)) {
            throw new CustomException("400", "Invalid account selection");
        }
        // Validate the entire selection before deleting any row.
        for (Integer id : ids) {
            if (selectManagedById(id, role) == null) {
                throw new CustomException("400", "Account selection contains another account role");
            }
        }
        for (Integer id : ids) {
            deleteManaged(id, role);
        }
    }

    /** Personal profile edits, used for the currently signed-in account only. */
    public void updateById(Admin admin) {
        if (admin.getId() == null || staffMapper.selectById(admin.getId()) == null) {
            throw new CustomException("404", "Account not found");
        }
        admin.setPassword(null);
        admin.setRole(null);
        admin.setUsername(null);
        staffMapper.updateById(admin);
    }

    public Admin selectById(Integer id) {
        return staffMapper.selectById(id);
    }

    public Admin login(Account account) {
        if (!"STAFF".equals(account.getRole())) {
            throw new CustomException("403", "Staff sign-in only");
        }
        Admin dbAdmin = staffMapper.selectByUsername(account.getUsername());
        if (ObjectUtil.isNull(dbAdmin)) {
            throw new CustomException(ResultCodeEnum.USER_NOT_EXIST_ERROR);
        }
        if (!matches(account.getPassword(), dbAdmin.getPassword())) {
            throw new CustomException(ResultCodeEnum.USER_ACCOUNT_ERROR);
        }
        if (!dbAdmin.getPassword().startsWith("$2")) {
            dbAdmin.setPassword(encoder.encode(account.getPassword()));
            staffMapper.updateById(dbAdmin);
        }
        String token = tokenUtils.createToken(dbAdmin.getId() + "-" + dbAdmin.getRole(), dbAdmin.getPassword());
        dbAdmin.setToken(token);
        return dbAdmin;
    }

    public void resetPassword(int id, String role, String newPassword) {
        if (newPassword == null || newPassword.length() < 8 || newPassword.length() > 72) {
            throw new CustomException("400", "Invalid new password");
        }
        if (staffMapper.resetPassword(id, role, encoder.encode(newPassword)) != 1) {
            throw new CustomException("404", "Account not found");
        }
    }

    public void updatePassword(Account account) {
        Admin dbAdmin = staffMapper.selectByUsername(account.getUsername());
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
        staffMapper.updateById(dbAdmin);
    }
}
