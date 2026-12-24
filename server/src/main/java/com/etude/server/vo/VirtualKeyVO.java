package com.etude.server.vo;

import com.fasterxml.jackson.annotation.JsonInclude;

/** 成员虚拟 Key 的接口投影。明文 value 只在创建 / 轮换响应里返回一次。 */
public record VirtualKeyVO(
    String name,
    String status,
    @JsonInclude(JsonInclude.Include.NON_NULL) String value,
    String createdAt,
    String expiresAt,
    String rotatedAt) {}
