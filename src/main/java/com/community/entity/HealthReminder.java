package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 健康提醒规则。 */
@Data
public class HealthReminder {
    public Long id;
    public Long elderlyId;
    public String type;
    public String content;
    public String repeatRule;
    public Date effectiveFrom;
    public Date effectiveTo;
    public Integer voiceEnabled;
    public Integer enabled;
    public Date nextTriggerTime;
    public Date createdAt;
}
