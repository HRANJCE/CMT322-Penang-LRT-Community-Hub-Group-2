package com.example.controller;

import com.example.common.Result;
import com.example.entity.Admin;
import com.example.exception.CustomException;
import com.example.service.AdminService;
import com.example.service.Phase5Service;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Objects;

/**
 * Administrator account management only. Staff accounts have a separate
 * controller and a separate sidebar page, even though both roles still use
 * the existing shared authentication table.
 */
@RestController
@RequestMapping("/admin")
public class AdminController {

    @Resource
    private AdminService service;

    @Resource
    private Phase5Service phase5;

    private static final String ROLE = "ADMIN";

    @PostMapping("/add")
    public Result add(@RequestBody Admin account, HttpServletRequest req) {
        service.addManaged(account, ROLE);
        phase5.audit(req, "ACCOUNT_CREATE", "admin", account.getId(), ROLE);
        return Result.success();
    }

    @PutMapping("/update")
    public Result update(@RequestBody Admin account, HttpServletRequest req) {
        service.updateManaged(account, ROLE);
        phase5.audit(req, "ACCOUNT_UPDATE", "admin", account.getId(), ROLE);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result delete(@PathVariable Integer id, HttpServletRequest req) {
        if (Objects.equals(id, Phase5Service.id(req))) {
            throw new CustomException("400", "Cannot delete your own account");
        }
        service.deleteManaged(id, ROLE);
        phase5.audit(req, "ACCOUNT_DELETE", "admin", id, ROLE);
        return Result.success();
    }

    @DeleteMapping("/delete/batch")
    public Result deleteBatch(@RequestBody List<Integer> ids, HttpServletRequest req) {
        service.deleteManagedBatch(ids, ROLE, Phase5Service.id(req));
        for (Integer id : ids) {
            phase5.audit(req, "ACCOUNT_DELETE", "admin", id, ROLE);
        }
        return Result.success();
    }

    @GetMapping("/selectById/{id}")
    public Result selectById(@PathVariable Integer id) {
        Admin row = service.selectManagedById(id, ROLE);
        if (row != null) {
            row.setPassword(null);
        }
        return Result.success(row);
    }

    @GetMapping("/selectAll")
    public Result all(Admin query) {
        List<Admin> rows = service.selectManagedAll(query, ROLE);
        rows.forEach(row -> row.setPassword(null));
        return Result.success(rows);
    }

    @GetMapping("/selectPage")
    public Result page(Admin query, @RequestParam(defaultValue = "1") int pageNum,
                       @RequestParam(defaultValue = "10") int pageSize) {
        PageInfo<Admin> result = service.selectManagedPage(query, pageNum, pageSize, ROLE);
        result.getList().forEach(row -> row.setPassword(null));
        return Result.success(result);
    }
}
