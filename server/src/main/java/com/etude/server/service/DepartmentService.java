package com.etude.server.service;

import com.etude.server.dto.DepartmentCreateRequest;
import com.etude.server.dto.DepartmentQuotaRequest;
import com.etude.server.dto.DepartmentUpdateRequest;
import com.etude.server.vo.DepartmentListVO;
import com.etude.server.vo.DepartmentQuotaVO;
import com.etude.server.vo.DepartmentVO;

/** 部门与部门额度（企业控制台 A-05）。 */
public interface DepartmentService {

  /** 列出企业全部部门及成员数。 */
  DepartmentListVO listDepartments(String tenantId);

  /** 查询部门详情及乐观锁版本。 */
  DepartmentVO getDepartment(String tenantId, String departmentId);

  /** 读取部门在网关侧的月度额度与本月已用量。 */
  DepartmentQuotaVO getQuota(String tenantId, String departmentId);

  /** 创建部门：先在网关建 Team，再写入本地部门表。 */
  DepartmentVO createDepartment(
      String tenantId, DepartmentCreateRequest request, String idempotencyKey);

  /** 修改部门名称或负责人，同步更新网关 Team。 */
  DepartmentVO updateDepartment(
      String tenantId, String departmentId, DepartmentUpdateRequest request, String idempotencyKey);

  /** 删除空部门（无成员、无项目）并删除网关 Team。 */
  void deleteDepartment(String tenantId, String departmentId);

  /** 调整部门月度令牌额度（写网关 Team，校验不低于已用且不超企业余额）。 */
  DepartmentQuotaVO updateQuota(
      String tenantId, String quotaId, DepartmentQuotaRequest request);
}
