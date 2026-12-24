package com.etude.server.vo;

/** 批量导入成功行。 */
public record ImportItemVO(
    int row, String id, String name, String account, String deptId, String status) {}
