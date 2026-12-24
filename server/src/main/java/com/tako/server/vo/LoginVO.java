package com.tako.server.vo;

/** 登录成功返回。 */
public record LoginVO(
    String accessToken,
    String refreshToken,
    String tokenType,
    int expiresIn,
    UserVO user) {}
