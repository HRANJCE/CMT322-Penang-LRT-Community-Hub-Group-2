package com.example.entity;

public class Notice {
    private Integer id;
    private String title;
    private String content;
    private String time;
    private String titleZh;
    private String titleMs;
    private String contentZh;
    private String contentMs;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getTime() {
        return time;
    }

    public void setTime(String time) {
        this.time = time;
    }

    public String getTitleZh() {
        return titleZh;
    }

    public void setTitleZh(String v) {
        titleZh = v;
    }

    public String getTitleMs() {
        return titleMs;
    }

    public void setTitleMs(String v) {
        titleMs = v;
    }

    public String getContentZh() {
        return contentZh;
    }

    public void setContentZh(String v) {
        contentZh = v;
    }

    public String getContentMs() {
        return contentMs;
    }

    public void setContentMs(String v) {
        contentMs = v;
    }
}
