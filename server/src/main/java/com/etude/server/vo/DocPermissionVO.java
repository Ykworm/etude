package com.etude.server.vo;

/** 文档服务权限回调结果。 */
public record DocPermissionVO(
    String userId, String userName, boolean canRead, boolean canWrite, String role) {}
