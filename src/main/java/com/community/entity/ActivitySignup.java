package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 活动报名与签到。 */
@Data
public class ActivitySignup {
    public Long id;
    public Long activityId;
    public Long userId;
    public Long elderlyId;
    public Date signTime;
    public String signinStatus;
}
