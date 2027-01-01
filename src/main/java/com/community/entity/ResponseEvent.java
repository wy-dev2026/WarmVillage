package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 响应事件（核心表）：chain_id + parent_event_id 表达升级链路。 */
@Data
public class ResponseEvent {
    public Long id;
    public String chainId;
    public Long parentEventId;
    public Long callRecordId;
    public Long elderlyId;
    public Integer level;
    public String path;
    public String triggerCondition;
    public String targetType;
    public Long targetId;
    public String status;
    public Date notifyTime;
    public Date deadline;
    public Long handlerId;
    public String handleResult;
    public Date closedAt;
    public Integer version;
    public Date createdAt;

    /** 状态常量 */
    public static final String ST_PENDING_NOTIFY = "待通知";
    public static final String ST_NOTIFIED = "已通知";
    public static final String ST_PENDING_RECEIPT = "待回执";
    public static final String ST_CLOSED = "已关闭";
    public static final String ST_UPGRADED = "已升级";
    public static final String ST_EXPIRED = "已过期";
}
