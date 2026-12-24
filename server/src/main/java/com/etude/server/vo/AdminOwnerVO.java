package com.etude.server.vo;

/** 主管理员摘要。 */
public record AdminOwnerVO(
    String id,
    String name,
    String account,
    String email,
    String deptId,
    String deptName,
    String status,
    String lastLoginAt) {}
