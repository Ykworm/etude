package com.etude.server.service;

import com.etude.server.vo.DepartmentQuotaListVO;
import com.etude.server.vo.EnterpriseQuotaVO;

/** 企业与部门月度额度。数值只读写模型网关。 */
public interface QuotaService {

  /** 读取企业月度令牌额度上限、已用与部门分配总额。 */
  EnterpriseQuotaVO getEnterpriseQuota(String tenantId);

  /** 分页查询企业下各部门的月度额度与已用明细。 */
  DepartmentQuotaListVO listDepartmentQuotas(
      String tenantId, String deptId, Integer page, Integer pageSize);
}
