package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 用户（RBAC）。 */
@Data
public class User {
    public Long id;
    public String username;
    public String password;
    public String realName;
    public String phone;
    public String role;
    public String gridName;
    public Integer status;
    public Date createdAt;
}
