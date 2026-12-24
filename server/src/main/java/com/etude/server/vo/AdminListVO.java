package com.etude.server.vo;

/** 管理员页组合资源。 */
public record AdminListVO(
    AdminOwnerVO owner,
    DeputyListVO deputies,
    long memberCount,
    long appointableCount) {}
