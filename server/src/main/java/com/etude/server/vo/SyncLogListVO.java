package com.etude.server.vo;

import java.util.List;

/** 同步记录列表信封。 */
public record SyncLogListVO(List<SyncLogVO> items, PageVO page) {}
