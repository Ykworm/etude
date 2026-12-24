package com.etude.server.vo;

import java.util.List;

/** 供应商密钥列表。 */
public record ProviderKeyListVO(
    List<ProviderKeyVO> items, List<ProviderOptionVO> availableProviders, PageVO page) {}
