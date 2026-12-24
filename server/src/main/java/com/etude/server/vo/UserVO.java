package com.etude.server.vo;

/** 登录响应里的用户摘要。 */
public record UserVO(
    String id, String name, String role, String enterpriseId, String deptId, String source) {}
