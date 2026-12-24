package com.etude.server.vo;

/** 当前成员资料。 */
public record ProfileVO(
    String id,
    String name,
    String account,
    String email,
    String role,
    String enterpriseId,
    String deptId,
    String source) {}
