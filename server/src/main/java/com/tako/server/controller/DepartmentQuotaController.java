package com.tako.server.controller;

import com.tako.server.common.Result;
import com.tako.server.dto.DepartmentQuotaRequest;
import com.tako.server.service.DepartmentService;
import com.tako.server.vo.DepartmentQuotaVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 部门额度写入（FEAT-A-05-08）：只写网关，本地不存副本。 */
@RestController
@RequestMapping("/api/tenants/{tenantId}/department-quotas")
public class DepartmentQuotaController {

  private final DepartmentService departmentService;

  public DepartmentQuotaController(DepartmentService departmentService) {
    this.departmentService = departmentService;
  }

  @PatchMapping("/{quotaId}")
  public Result<DepartmentQuotaVO> updateQuota(
      @PathVariable String tenantId,
      @PathVariable String quotaId,
      @Valid @RequestBody DepartmentQuotaRequest request) {
    return Result.ok(departmentService.updateQuota(tenantId, quotaId, request));
  }
}
