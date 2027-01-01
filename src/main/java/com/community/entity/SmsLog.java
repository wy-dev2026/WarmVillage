package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 短信发送日志（模拟适配器）。 */
@Data
public class SmsLog {
    public Long id;
    public String phone;
    public String scene;
    public String content;
    public String status;
    public Date createdAt;
}
