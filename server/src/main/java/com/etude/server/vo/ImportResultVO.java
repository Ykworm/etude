package com.etude.server.vo;

import java.util.List;

/** 批量导入结果。 */
public record ImportResultVO(
    int total,
    int added,
    int updated,
    int failed,
    List<ImportItemVO> items,
    List<ImportFailedItemVO> failedItems) {}
