package com.etude.server.vo;

/** 本企业启用密钥覆盖的模型。 */
public record ModelVO(
    String id,
    String name,
    String vendorId,
    String vendorName,
    Double contextLen,
    Double priceIn,
    Double priceOut,
    boolean enabled,
    ModelVisibleVO visible,
    String updatedAt,
    int version) {}
