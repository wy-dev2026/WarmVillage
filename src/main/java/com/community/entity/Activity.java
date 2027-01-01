package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 社区活动。 */
@Data
public class Activity {
    public Long id;
    public String title;
    public String type;
    public String content;
    public String cover;
    public Date startTime;
    public Date endTime;
    public String place;
    public Integer quota;
    public Integer signupCount;
    public String status;
    public Date createdAt;
}
