package com.etude.server.vo;

/** 客户端登录授权响应：一次性授权码、带码的回环重定向地址、有效期（秒）。 */
public record ClientAuthorizeVO(String code, String redirectUrl, int expiresIn) {}
