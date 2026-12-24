package com.etude.server.vo;

/** 副管理员列表项。 */
public record DeputyVO(
    String id,
    String name,
    String account,
    String email,
    String deptId,
    String deptName,
    String status,
    String lastLoginAt,
    String appointedAt) {}
