package com.tako.server.controller;

import com.tako.server.common.Result;
import com.tako.server.dto.DepartmentCreateRequest;
import com.tako.server.dto.DepartmentUpdateRequest;
import com.tako.server.service.DepartmentService;
import com.tako.server.vo.DepartmentListVO;
import com.tako.server.vo.DepartmentQuotaVO;
import com.tako.server.vo.DepartmentVO;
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

  @GetMapping
  public Result<DepartmentListVO> list(@PathVariable String tenantId) {
    return Result.ok(departmentService.listDepartments(tenantId));
  }

  @PostMapping
  public Result<DepartmentVO> create(
      @PathVariable String tenantId,
      @Valid @RequestBody DepartmentCreateRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return Result.ok(departmentService.createDepartment(tenantId, request, idempotencyKey));
  }

  @GetMapping("/{departmentId}")
  public Result<DepartmentVO> detail(
      @PathVariable String tenantId, @PathVariable String departmentId) {
    return Result.ok(departmentService.getDepartment(tenantId, departmentId));
  }

  @PatchMapping("/{departmentId}")
  public Result<DepartmentVO> update(
      @PathVariable String tenantId,
      @PathVariable String departmentId,
      @Valid @RequestBody DepartmentUpdateRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return Result.ok(
        departmentService.updateDepartment(tenantId, departmentId, request, idempotencyKey));
  }

  @DeleteMapping("/{departmentId}")
  public ResponseEntity<Void> delete(
      @PathVariable String tenantId, @PathVariable String departmentId) {
    departmentService.deleteDepartment(tenantId, departmentId);
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/{departmentId}/quota")
  public Result<DepartmentQuotaVO> quota(
      @PathVariable String tenantId, @PathVariable String departmentId) {
    return Result.ok(departmentService.getQuota(tenantId, departmentId));
  }
}
