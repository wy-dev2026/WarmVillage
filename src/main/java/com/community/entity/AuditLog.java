package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 审计日志。 */
@Data
public class AuditLog {
    public Long id;
    public Long userId;
    public String action;
    public String detail;
    public String ip;
    public Date createdAt;
}
