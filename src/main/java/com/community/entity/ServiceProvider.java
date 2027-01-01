package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 服务商（第三方公司，平台不自营）。 */
@Data
public class ServiceProvider {
    public Long id;
    public Long userId;
    public String companyName;
    public String qualification;
    public String serviceScope;
    public String serviceArea;
    public String contactName;
    public String contactPhone;
    public String agreementStatus;
    public Double rating;
    public String status;
    public Date createdAt;
}
