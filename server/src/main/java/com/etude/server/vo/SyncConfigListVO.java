package com.etude.server.vo;

import java.util.List;

/** 同步配置列表信封。 */
public record SyncConfigListVO(List<SyncConfigVO> items, PageVO page) {}
