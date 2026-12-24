package com.etude.server.vo;

/** 控制台虚拟 Key 列表行。value 只给本企业管理员看和复制，不写日志。 */
public record VirtualKeyItemVO(
    String memberId,
    String memberName,
    String account,
    String deptId,
    String deptName,
    String name,
    String status,
    String value,
    String createdAt,
    String expiresAt,
    String rotatedAt) {}
