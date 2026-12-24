package com.etude.server.vo;

/** 部门额度（只读网关，不存本地副本）。 */
public record DepartmentQuotaVO(
    String id,
    String deptId,
    String period,
    long tokenQuota,
    long usedTokens,
    long remainingTokens,
    double usedPercent) {}
