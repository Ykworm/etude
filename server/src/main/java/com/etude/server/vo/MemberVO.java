package com.etude.server.vo;

import com.fasterxml.jackson.annotation.JsonInclude;

/** 成员资源：列表项 / 详情 / 写操作共用；version、usage 等字段只在对应响应里出现。 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MemberVO(
    String id,
    String name,
    String account,
    String email,
    String phone,
    String deptId,
    String deptName,
    String role,
    String status,
    String source,
    VirtualKeyVO virtualKey,
    String lastLoginAt,
    String createdAt,
    Integer version,
    MemberUsageVO usage) {}
