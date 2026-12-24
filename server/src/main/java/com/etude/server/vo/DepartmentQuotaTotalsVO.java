package com.etude.server.vo;

/** 部门额度合计。 */
public record DepartmentQuotaTotalsVO(long tokenQuota, long usedTokens, int deptCount) {}
