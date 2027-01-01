package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 智能客服问答日志。 */
@Data
public class AiQuestionLog {
    public Long id;
    public Long userId;
    public String question;
    public String answer;
    public String hitType;
    public Date createdAt;
}
