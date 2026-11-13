package com.example.controller;

import com.example.common.Result;
import com.example.entity.Admin;
import com.example.service.AdminService;
import com.example.service.Phase5Service;
import com.example.exception.CustomException;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/admin")
public class AdminController {

    @Resource
    private AdminService service;

    @Resource
    private Phase5Service phase5;

    @PostMapping("/add")
    public Result add(@RequestBody
    Admin admin, HttpServletRequest req) {
        if (!Set.of("ADMIN", "STAFF").contains(admin.getRole() == null ? "ADMIN" : admin.getRole())) {
            throw new CustomException("400", "Invalid role");
        }
        service.add(admin);
        phase5.audit(req, "ACCOUNT_CREATE", "admin", admin.getId(), admin.getRole());
        return Result.success();
    }

    @PutMapping("/update")
    public Result update(@RequestBody
    Admin admin, HttpServletRequest req) {
        service.updateById(admin);
        phase5.audit(req, "ACCOUNT_UPDATE", "admin", admin.getId(), null);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result delete(@PathVariable Integer id, HttpServletRequest req) {
        if (id == Phase5Service.id(req)) {
            throw new CustomException("400", "Cannot delete your own account");
        }
        service.deleteById(id);
        phase5.audit(req, "ACCOUNT_DELETE", "admin", id, null);
        return Result.success();
    }

    @DeleteMapping("/delete/batch")
    public Result deleteBatch(@RequestBody List<Integer> ids, HttpServletRequest req) {
        if (ids.size() > 100 || ids.contains(Phase5Service.id(req))) {
            throw new CustomException("400", "Invalid account selection");
        }
        service.deleteBatch(ids);
        for (Integer id : ids) {
            phase5.audit(req, "ACCOUNT_DELETE", "admin", id, null);
        }
        return Result.success();
    }

    @GetMapping("/selectById/{id}")
    public Result selectById(@PathVariable Integer id) {
        Admin row = service.selectById(id);
        if (row != null) {
            row.setPassword(null);
        }
        return Result.success(row);
    }

    @GetMapping("/selectAll")
    public Result all(Admin query) {
        List<Admin> rows = service.selectAll(query);
        rows.forEach((a) ->a.setPassword(null));
        return Result.success(rows);
    }

    @GetMapping("/selectPage")
    public Result page(Admin query, @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        PageInfo<Admin> page = service.selectPage(query, Math.max(1, pageNum), Math.max(1,
                Math.min(pageSize, 100)));
        page.getList().forEach((a) ->a.setPassword(null));
        return Result.success(page);
    }
}
