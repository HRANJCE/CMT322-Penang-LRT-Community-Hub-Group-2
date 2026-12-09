package com.example.controller;

import com.example.common.Result;
import com.example.entity.Admin;
import com.example.service.StaffService;
import com.example.service.Phase5Service;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Staff accounts can only be created and managed by an administrator. */
@RestController
@RequestMapping("/staff")
public class StaffController {

    @Resource
    private StaffService service;

    @Resource
    private Phase5Service phase5;

    private static final String ROLE = "STAFF";

    @PostMapping("/add")
    public Result add(@RequestBody Admin account, HttpServletRequest req) {
        service.addManaged(account, ROLE);
        phase5.audit(req, "STAFF_CREATE", "staff", account.getId(), ROLE);
        return Result.success();
    }

    @PutMapping("/update")
    public Result update(@RequestBody Admin account, HttpServletRequest req) {
        service.updateManaged(account, ROLE);
        phase5.audit(req, "STAFF_UPDATE", "staff", account.getId(), ROLE);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result delete(@PathVariable Integer id, HttpServletRequest req) {
        service.deleteManaged(id, ROLE);
        phase5.audit(req, "STAFF_DELETE", "staff", id, ROLE);
        return Result.success();
    }

    @DeleteMapping("/delete/batch")
    public Result deleteBatch(@RequestBody List<Integer> ids, HttpServletRequest req) {
        service.deleteManagedBatch(ids, ROLE, null);
        for (Integer id : ids) {
            phase5.audit(req, "STAFF_DELETE", "staff", id, ROLE);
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
