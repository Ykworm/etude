package com.etude.server.vo;

/** 客户端登录成功返回：短期访问令牌 + 一次性轮换的刷新令牌。 */
public record ClientTokenVO(
    String accessToken,
    String refreshToken,
    String tokenType,
    int expiresIn,
    UserVO user) {}
