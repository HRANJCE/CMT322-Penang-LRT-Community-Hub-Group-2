package com.example.controller;

import com.example.common.Result;
import com.example.entity.Notice;
import com.example.service.NoticeService;
import com.example.service.LocalizationService;
import org.springframework.transaction.annotation.Transactional;
import java.util.Map;
import java.util.HashMap;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;
import java.util.List;

/**
 * 前端请求接口
 */
@RestController
@RequestMapping("/notice")
public class NoticeController {

    @Resource
    private NoticeService noticeService;

    @Resource
    private com.example.service.Phase5Service phase5;

    @Resource
    private LocalizationService localization;

    private Notice attach(Notice n) {
        if (n == null) {
            return null;
        }
        Map<String, Object> v = localization.translations("notice", n.getId());
        n.setTitleZh((String)v.get("titleZh"));
        n.setTitleMs((String)v.get("titleMs"));
        n.setContentZh((String)v.get("contentZh"));
        n.setContentMs((String)v.get("contentMs"));
        return n;
    }

    private Map<String, Object> localeValues(Notice n) {
        Map<String, Object> v = new HashMap<>();
        v.put("titleZh", n.getTitleZh());
        v.put("titleMs", n.getTitleMs());
        v.put("contentZh", n.getContentZh());
        v.put("contentMs", n.getContentMs());
        return v;
    }

    /**
     * 新增
     */
    @PostMapping("/add")
    @Transactional
    public Result add(@RequestBody
    Notice notice, jakarta.servlet.http.HttpServletRequest req) {
        noticeService.add(notice);
        localization.save("notice", notice.getId(), localeValues(notice));
        phase5.audit(req, "NOTICE_CREATE", "notice", notice.getId(), null);
        return Result.success();
    }

    /**
     * 修改
     */
    @PutMapping("/update")
    @Transactional
    public Result update(@RequestBody
    Notice notice, jakarta.servlet.http.HttpServletRequest req) {
        noticeService.updateById(notice);
        localization.save("notice", notice.getId(), localeValues(notice));
        phase5.audit(req, "NOTICE_UPDATE", "notice", notice.getId(), null);
        return Result.success();
    }

    /**
     * 单个删除
     */
    @DeleteMapping("/delete/{id}")
    public Result delete(@PathVariable Integer id, jakarta.servlet.http.HttpServletRequest req) {
        noticeService.deleteById(id);
        localization.remove("notice", id);
        phase5.audit(req, "NOTICE_DELETE", "notice", id, null);
        return Result.success();
    }

    /**
     * 批量删除
     */
    @DeleteMapping("/delete/batch")
    public Result delete(@RequestBody List<Integer> ids, jakarta.servlet.http.HttpServletRequest req) {
        noticeService.deleteBatch(ids);
        for (Integer id : ids) {
            localization.remove("notice", id);
            phase5.audit(req, "NOTICE_DELETE", "notice", id, null);
        }
        return Result.success();
    }

    /**
     * 单个查询
     */
    @GetMapping("/selectById/{id}")
    public Result selectById(@PathVariable Integer id) {
        Notice notice = noticeService.selectById(id);
        return Result.success(attach(notice));
    }

    /**
     * 查询所有
     */
    @GetMapping("/selectAll")
    public Result selectAll(Notice notice) {
        List<Notice> list = noticeService.selectAll(notice);
        list.forEach(this::attach);
        return Result.success(list);
    }

    /**
     * 分页查询
     */
    @GetMapping("/selectPage")
    public Result selectPage(Notice notice, @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        PageInfo<Notice> pageInfo = noticeService.selectPage(notice, pageNum, pageSize);
        pageInfo.getList().forEach(this::attach);
        return Result.success(pageInfo);
    }
}
