package com.etude.server.vo;

/** A-08 部门额度列表的一行。 */
public record DepartmentQuotaItemVO(
    String id,
    String deptId,
    String deptName,
    String period,
    String resetDuration,
    long tokenQuota,
    long usedTokens,
    long remainTokens,
    double usagePercent,
    int version) {}
