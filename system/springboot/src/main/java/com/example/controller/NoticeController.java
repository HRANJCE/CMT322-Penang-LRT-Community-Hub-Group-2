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
    @Resource private com.example.service.OfficialTranslationService translations;

    private Notice attach(Notice n) {
        if (n == null) {
            return null;
        }
        Map<String, Object> v = localization.translations("notice", n.getId());
        n.setTitleEn((String)v.get("titleEn"));
        n.setContentEn((String)v.get("contentEn"));
        n.setTitleZh((String)v.get("titleZh"));
        n.setTitleMs((String)v.get("titleMs"));
        n.setContentZh((String)v.get("contentZh"));
        n.setContentMs((String)v.get("contentMs"));
        return n;
    }

    private Map<String,Object> originals(Notice n) {
        Map<String,Object> values=new HashMap<>(); values.put("title",n.getTitle()); values.put("content",n.getContent()); return values;
    }
    private void validate(Notice n) {
        if(n.getTitle()==null || n.getTitle().isBlank() || n.getContent()==null || n.getContent().isBlank())
            throw new com.example.exception.CustomException("400","Required parameter missing");
        if(n.getTitle().length()>255 || n.getContent().length()>5000)
            throw new com.example.exception.CustomException("400","Text is too long");
    }

    /**
     * 新增
     */
    @PostMapping("/add")
    @Transactional
    public Result add(@RequestBody
    Notice notice, jakarta.servlet.http.HttpServletRequest req) {
        validate(notice);
        notice.setId(null);
        noticeService.add(notice);
        translations.saved("notice",notice.getId());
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
        validate(notice);
        Notice old=noticeService.lock(notice.getId());
        if(old==null) throw new com.example.exception.CustomException("404","Record not found");
        noticeService.updateById(notice);
        localization.invalidateChanged("notice",notice.getId(),originals(old),originals(notice));
        translations.saved("notice",notice.getId());
        phase5.audit(req, "NOTICE_UPDATE", "notice", notice.getId(), null);
        return Result.success();
    }

    /**
     * 单个删除
     */
    @DeleteMapping("/delete/{id}")
    @Transactional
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
    @Transactional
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
    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Result selectById(@PathVariable Integer id) {
        Notice notice = noticeService.selectById(id);
        return Result.success(attach(notice));
    }

    /**
     * 查询所有
     */
    @GetMapping("/selectAll")
    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Result selectAll(Notice notice) {
        List<Notice> list = noticeService.selectAll(notice);
        list.forEach(this::attach);
        return Result.success(list);
    }

    /**
     * 分页查询
     */
    @GetMapping("/selectPage")
    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Result selectPage(Notice notice, @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        PageInfo<Notice> pageInfo = noticeService.selectPage(notice, pageNum, pageSize);
        pageInfo.getList().forEach(this::attach);
        return Result.success(pageInfo);
    }
}
