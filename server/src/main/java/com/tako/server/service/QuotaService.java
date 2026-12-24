package com.tako.server.service;

import com.tako.server.vo.DepartmentQuotaListVO;
import com.tako.server.vo.EnterpriseQuotaVO;

/** 企业与部门月度额度。数值只读写模型网关。 */
public interface QuotaService {

  EnterpriseQuotaVO getEnterpriseQuota(String tenantId);

  DepartmentQuotaListVO listDepartmentQuotas(
      String tenantId, String deptId, Integer page, Integer pageSize);
}
