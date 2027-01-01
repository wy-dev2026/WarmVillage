package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 全局语音播报日志。 */
@Data
public class TtsLog {
    public Long id;
    public Long elderlyId;
    public String text;
    public String channel;
    public String status;
    public Date createdAt;
}
