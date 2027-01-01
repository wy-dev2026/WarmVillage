package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 提醒实例。 */
@Data
public class ReminderTask {
    public Long id;
    public Long reminderId;
    public Long elderlyId;
    public Date planTime;
    public Date pushTime;
    public String channel;
    public String playStatus;
    public String confirmStatus;
    public String remark;
    public Date createdAt;
}
