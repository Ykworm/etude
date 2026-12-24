package com.etude.server.vo;

/** 网页刷新成功返回：新的访问令牌与刷新令牌。 */
public record RefreshVO(
    String accessToken, String refreshToken, String tokenType, int expiresIn) {}
