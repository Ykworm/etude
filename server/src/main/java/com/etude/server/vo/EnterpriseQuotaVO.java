package com.etude.server.vo;

/** 企业月度额度卡。上限和已用都读网关 Customer，网站不存副本。 */
public record EnterpriseQuotaVO(
    String id,
    String tenantId,
    String period,
    String resetDuration,
    long tokenQuota,
    long usedTokens,
    long departmentQuotaTotal,
    long allocatedTokens,
    long unallocatedTokens,
    double usagePercent,
    boolean setByPlatform) {}
