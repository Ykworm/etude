package com.tako.server.vo;

import java.util.List;

/** 部门额度列表。 */
public record DepartmentQuotaListVO(
    List<DepartmentQuotaItemVO> items, DepartmentQuotaTotalsVO totals, PageVO page) {}
