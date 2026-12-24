package com.etude.server.controller;

import com.etude.server.common.Result;
import com.etude.server.service.QuotaService;
import com.etude.server.vo.EnterpriseQuotaVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 企业月度额度卡（FEAT-A08-01）。租户侧只读。 */
@RestController
@RequestMapping("/api/tenants/{tenantId}/quota")
public class TenantQuotaController {

  private final QuotaService quotaService;

  public TenantQuotaController(QuotaService quotaService) {
    this.quotaService = quotaService;
  }

  /** 读取企业月度令牌额度上限、已用与部门分配汇总。 */
  @GetMapping
  public Result<EnterpriseQuotaVO> get(@PathVariable String tenantId) {
    return Result.ok(quotaService.getEnterpriseQuota(tenantId));
  }
}
