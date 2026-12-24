package com.etude.server.vo;

/** 批量导入失败行。 */
public record ImportFailedItemVO(int row, String name, String account, String code, String reason) {}
