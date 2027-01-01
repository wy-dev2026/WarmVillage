package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 通知公告 / 政务宣传（仅宣传，不办理业务）。 */
@Data
public class Notice {
    public Long id;
    public String title;
    public String type;
    /** 等级：普通/重要/紧急 */
    public String level;
    public String content;
    public String cover;
    /** 发文机关（政府公文） */
    public String issuer;
    /** 发文字号，如 幸街办发〔2026〕18号 */
    public String docNo;
    /** 成文日期 yyyy-MM-dd */
    public String pubDate;
    /** 生效开始时间 yyyy-MM-dd HH:mm（停水停电等） */
    public String effectiveStart;
    /** 生效结束时间 yyyy-MM-dd HH:mm */
    public String effectiveEnd;
    /** 影响范围，如 3号楼2单元 */
    public String area;
    /** 是否置顶 0/1 */
    public Integer pinned;
    /** 状态：已发布/草稿/已下架 */
    public String status;
    public Long publisherId;
    public Date createdAt;
}
