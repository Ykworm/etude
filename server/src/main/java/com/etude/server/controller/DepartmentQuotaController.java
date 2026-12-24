package com.etude.server.controller;

import com.etude.server.common.Result;
import com.etude.server.dto.DepartmentQuotaRequest;
import com.etude.server.service.DepartmentService;
import com.etude.server.service.QuotaService;
import com.etude.server.vo.DepartmentQuotaListVO;
import com.etude.server.vo.DepartmentQuotaVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 部门额度：列表读网关 Team，写入也只改网关。 */
@RestController
@RequestMapping("/api/tenants/{tenantId}/department-quotas")
public class DepartmentQuotaController {

  private final DepartmentService departmentService;
  private final QuotaService quotaService;

  public DepartmentQuotaController(DepartmentService departmentService, QuotaService quotaService) {
    this.departmentService = departmentService;
    this.quotaService = quotaService;
  }

  /** 查询企业下各部门月度额度列表与合计。 */
  @GetMapping
  public Result<DepartmentQuotaListVO> list(
      @PathVariable String tenantId,
      @RequestParam(required = false) String deptId,
      @RequestParam(required = false) Integer page,
      @RequestParam(required = false) Integer pageSize) {
    return Result.ok(quotaService.listDepartmentQuotas(tenantId, deptId, page, pageSize));
  }

  /** 调整指定部门的月度令牌额度上限（写入网关 Team）。 */
  @PatchMapping("/{quotaId}")
  public Result<DepartmentQuotaVO> updateQuota(
      @PathVariable String tenantId,
      @PathVariable String quotaId,
      @Valid @RequestBody DepartmentQuotaRequest request) {
    return Result.ok(departmentService.updateQuota(tenantId, quotaId, request));
  }
}
