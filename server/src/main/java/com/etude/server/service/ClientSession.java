package com.etude.server.service;

/** 客户端访问令牌校验通过后的会话：成员、企业与绑定设备。 */
public record ClientSession(String memberId, String tenantId, String deviceId) {}
