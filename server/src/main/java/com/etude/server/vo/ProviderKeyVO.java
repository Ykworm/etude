package com.etude.server.vo;

import java.util.List;

/** 供应商密钥展示对象。只含掩码，不含明文。 */
public record ProviderKeyVO(
    String id,
    String gatewayKeyId,
    String provider,
    String providerName,
    String name,
    String maskedValue,
    String baseUrl,
    List<String> models,
    boolean enabled,
    String status,
    String updatedAt,
    int version) {}
