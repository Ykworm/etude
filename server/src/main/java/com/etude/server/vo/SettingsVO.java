package com.etude.server.vo;

/** 企业设置。 */
public record SettingsVO(
    String id,
    String name,
    String mark,
    String status,
    String ownerName,
    String adminAccount,
    String createdAt,
    long memberCount,
    long departmentCount,
    long projectCount,
    int version) {}
