package com.tako.server.service;

import com.tako.server.dto.DepartmentCreateRequest;
import com.tako.server.dto.DepartmentQuotaRequest;
import com.tako.server.dto.DepartmentUpdateRequest;
import com.tako.server.vo.DepartmentListVO;
import com.tako.server.vo.DepartmentQuotaVO;
import com.tako.server.vo.DepartmentVO;

/** 部门与部门额度（企业控制台 A-05）。 */
public interface DepartmentService {

  DepartmentListVO listDepartments(String tenantId);

  DepartmentVO getDepartment(String tenantId, String departmentId);

  DepartmentQuotaVO getQuota(String tenantId, String departmentId);

  DepartmentVO createDepartment(
      String tenantId, DepartmentCreateRequest request, String idempotencyKey);

  DepartmentVO updateDepartment(
      String tenantId, String departmentId, DepartmentUpdateRequest request, String idempotencyKey);

  void deleteDepartment(String tenantId, String departmentId);

  DepartmentQuotaVO updateQuota(
      String tenantId, String quotaId, DepartmentQuotaRequest request);
}
