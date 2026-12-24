package com.etude.server.controller;

import com.etude.server.common.Result;
import com.etude.server.dto.DepartmentCreateRequest;
import com.etude.server.dto.DepartmentUpdateRequest;
import com.etude.server.service.DepartmentService;
import com.etude.server.vo.DepartmentListVO;
import com.etude.server.vo.DepartmentQuotaVO;
import com.etude.server.vo.DepartmentVO;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 部门（企业控制台 A-05）。 */
@RestController
@RequestMapping("/api/tenants/{tenantId}/departments")
public class DepartmentController {

  private final DepartmentService departmentService;

  public DepartmentController(DepartmentService departmentService) {
    this.departmentService = departmentService;
  }

  /** 查询企业下的部门列表与人数统计。 */
  @GetMapping
  public Result<DepartmentListVO> list(@PathVariable String tenantId) {
    return Result.ok(departmentService.listDepartments(tenantId));
  }

  /** 新建部门并同步在模型网关创建对应 Team。 */
  @PostMapping
  public Result<DepartmentVO> create(
      @PathVariable String tenantId,
      @Valid @RequestBody DepartmentCreateRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return Result.ok(departmentService.createDepartment(tenantId, request, idempotencyKey));
  }

  /** 查询单个部门详情及乐观锁版本。 */
  @GetMapping("/{departmentId}")
  public Result<DepartmentVO> detail(
      @PathVariable String tenantId, @PathVariable String departmentId) {
    return Result.ok(departmentService.getDepartment(tenantId, departmentId));
  }

  /** 更新部门名称或负责人，同步更新网关 Team 名称。 */
  @PatchMapping("/{departmentId}")
  public Result<DepartmentVO> update(
      @PathVariable String tenantId,
      @PathVariable String departmentId,
      @Valid @RequestBody DepartmentUpdateRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return Result.ok(
        departmentService.updateDepartment(tenantId, departmentId, request, idempotencyKey));
  }

  /** 删除空部门（无成员且无挂靠项目），并删除网关 Team。 */
  @DeleteMapping("/{departmentId}")
  public ResponseEntity<Void> delete(
      @PathVariable String tenantId, @PathVariable String departmentId) {
    departmentService.deleteDepartment(tenantId, departmentId);
    return ResponseEntity.noContent().build();
  }

  /** 读取部门在网关侧的月度令牌额度与已用量。 */
  @GetMapping("/{departmentId}/quota")
  public Result<DepartmentQuotaVO> quota(
      @PathVariable String tenantId, @PathVariable String departmentId) {
    return Result.ok(departmentService.getQuota(tenantId, departmentId));
  }
}
