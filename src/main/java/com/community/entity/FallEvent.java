package com.community.entity;

import lombok.Data;

import java.util.Date;

/** AI 跌倒检测事件：加速度触发 + 视觉核验的双校验结果。 */
@Data
public class FallEvent {
    public Long id;
    public Long elderlyId;
    public Integer motionFall;
    public String visionPosture;
    public Integer visionMock;
    public Double torsoAngle;
    public Double hipRatio;
    public String verifyResult;
    public String status;
    public String photoUrl;
    public Long ticketId;
    public Long eventId;
    public Integer handled;
    public String handleResult;
    public Date createdAt;
}
