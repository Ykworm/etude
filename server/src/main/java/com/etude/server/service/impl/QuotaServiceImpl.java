package com.etude.server.service.impl;

import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.DateTimes;
import com.etude.server.common.ErrorCodes;
import com.etude.server.entity.DepartmentRow;
import com.etude.server.entity.TenantDO;
import com.etude.server.mapper.DepartmentMapper;
import com.etude.server.service.GatewayNotFoundException;
import com.etude.server.service.GatewayService;
import com.etude.server.service.QuotaService;
import com.etude.server.service.TenantGuardService;
import com.etude.server.vo.DepartmentQuotaItemVO;
import com.etude.server.vo.DepartmentQuotaListVO;
import com.etude.server.vo.DepartmentQuotaTotalsVO;
import com.etude.server.vo.EnterpriseQuotaVO;
import com.etude.server.vo.PageVO;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 企业与部门月度额度：上限和已用只读网关 Customer / Team。 */
@Service
public class QuotaServiceImpl implements QuotaService {

  private final TenantGuardService guard;
  private final DepartmentMapper departmentMapper;
  private final GatewayService gatewayService;

  public QuotaServiceImpl(
      TenantGuardService guard, DepartmentMapper departmentMapper, GatewayService gatewayService) {
    this.guard = guard;
    this.departmentMapper = departmentMapper;
    this.gatewayService = gatewayService;
  }

  /** 读取企业月度额度上限、本月已用及部门分配总额。 */
  @Override
  public EnterpriseQuotaVO getEnterpriseQuota(String tenantId) {
    guard.requireConsoleAdmin(tenantId);
    TenantDO tenant = guard.requireTenant(tenantId);
    long tokenQuota = 0L;
    long usedTokens = 0L;
    String customerId = blankToNull(tenant.getGatewayCustomerId());
    if (customerId != null) {
      GatewayService.GatewayCustomer customer = gatewayService.getCustomer(customerId);
      if (customer != null) {
        usedTokens = customer.currentUsage();
        if (customer.quotaConfigured() && customer.tokenMaxLimit() != null) {
          tokenQuota = customer.tokenMaxLimit();
        }
      }
    }
    List<DepartmentQuotaItemVO> departments = loadDepartmentQuotas(tenantId, null);
    long departmentQuotaTotal = 0L;
    for (DepartmentQuotaItemVO item : departments) {
      departmentQuotaTotal += item.tokenQuota();
    }
    long unallocated = tokenQuota - departmentQuotaTotal;
    double usagePercent = percent(usedTokens, tokenQuota);
    return new EnterpriseQuotaVO(
        enterpriseQuotaId(tenantId),
        tenantId,
        DateTimes.currentPeriod(),
        BizConstants.QUOTA_RESET_DURATION,
        tokenQuota,
        usedTokens,
        departmentQuotaTotal,
        departmentQuotaTotal,
        unallocated,
        usagePercent,
        true);
  }

  /** 分页查询各部门月度额度及合计汇总。 */
  @Override
  public DepartmentQuotaListVO listDepartmentQuotas(
      String tenantId, String deptId, Integer page, Integer pageSize) {
    guard.requireConsoleAdmin(tenantId);
    guard.requireTenant(tenantId);
    int pageNo = pageOf(page);
    int size = pageSizeOf(pageSize, BizConstants.DEPARTMENT_QUOTA_PAGE_SIZE);
    String filterDeptId = blankToNull(deptId);
    List<DepartmentQuotaItemVO> all = loadDepartmentQuotas(tenantId, filterDeptId);
    long tokenQuota = 0L;
    long usedTokens = 0L;
    for (DepartmentQuotaItemVO item : all) {
      tokenQuota += item.tokenQuota();
      usedTokens += item.usedTokens();
    }
    int from = Math.min((pageNo - 1) * size, all.size());
    int to = Math.min(from + size, all.size());
    return new DepartmentQuotaListVO(
        all.subList(from, to),
        new DepartmentQuotaTotalsVO(tokenQuota, usedTokens, all.size()),
        new PageVO(pageNo, size, all.size()));
  }

  /** 查询本地部门并从网关读取对应 Team 的额度与已用量。 */
  private List<DepartmentQuotaItemVO> loadDepartmentQuotas(String tenantId, String deptId) {
    List<DepartmentRow> rows = departmentMapper.listRows(tenantId);
    Map<String, GatewayService.GatewayTeam> teams = indexTeams();
    List<DepartmentQuotaItemVO> items = new ArrayList<>();
    String period = DateTimes.currentPeriod();
    for (DepartmentRow row : rows) {
      if (deptId != null && !deptId.equals(row.getId())) {
        continue;
      }
      long tokenQuota = 0L;
      long usedTokens = 0L;
      String teamId = blankToNull(row.getGatewayTeamId());
      if (teamId != null) {
        GatewayService.GatewayTeam team = teams.get(teamId);
        if (team == null) {
          team = readTeam(teamId);
        }
        if (team != null) {
          usedTokens = team.currentUsage();
          if (team.quotaConfigured() && team.tokenMaxLimit() != null) {
            tokenQuota = team.tokenMaxLimit();
          }
        }
      }
      long remain = Math.max(tokenQuota - usedTokens, 0L);
      int version = row.getVersion() == null ? 1 : row.getVersion();
      items.add(
          new DepartmentQuotaItemVO(
              departmentQuotaId(row.getId()),
              row.getId(),
              row.getName(),
              period,
              BizConstants.QUOTA_RESET_DURATION,
              tokenQuota,
              usedTokens,
              remain,
              percent(usedTokens, tokenQuota),
              version));
    }
    return items;
  }

  /** 拉取网关全量 Team 并按 ID 建索引。 */
  private Map<String, GatewayService.GatewayTeam> indexTeams() {
    Map<String, GatewayService.GatewayTeam> teams = new HashMap<>();
    for (GatewayService.GatewayTeam team : gatewayService.listTeams()) {
      if (team.id() != null && !team.id().isBlank()) {
        teams.put(team.id(), team);
      }
    }
    return teams;
  }

  /** 按 Team ID 单条读取网关额度，不存在返回 null。 */
  private GatewayService.GatewayTeam readTeam(String teamId) {
    try {
      return gatewayService.getTeam(teamId);
    } catch (GatewayNotFoundException e) {
      return null;
    }
  }

  static String enterpriseQuotaId(String tenantId) {
    String suffix = tenantId == null ? "" : tenantId;
    if (suffix.startsWith("E-")) {
      suffix = suffix.substring(2);
    }
    return BizConstants.ENTERPRISE_QUOTA_ID_PREFIX + suffix;
  }

  static String departmentQuotaId(String departmentId) {
    String suffix = departmentId == null ? "" : departmentId;
    if (suffix.startsWith(BizConstants.DEPARTMENT_ID_PREFIX)) {
      suffix = suffix.substring(BizConstants.DEPARTMENT_ID_PREFIX.length());
    }
    return BizConstants.DEPARTMENT_QUOTA_ID_PREFIX + suffix;
  }

  private static double percent(long used, long quota) {
    if (quota <= 0) {
      return 0.0;
    }
    return Math.round(used * 1000.0 / quota) / 10.0;
  }

  private static int pageOf(Integer page) {
    if (page == null) {
      return BizConstants.DEFAULT_PAGE;
    }
    if (page < 1) {
      throw badRequest("page", "page 必须大于 0");
    }
    return page;
  }

  private static int pageSizeOf(Integer pageSize, int defaultSize) {
    if (pageSize == null) {
      return defaultSize;
    }
    if (pageSize < 1 || pageSize > BizConstants.MAX_PAGE_SIZE) {
      throw badRequest("pageSize", "pageSize 超出范围");
    }
    return pageSize;
  }

  private static BusinessException badRequest(String field, String message) {
    return new BusinessException(ErrorCodes.BAD_REQUEST, 400, message, Map.of("field", field));
  }

  private static String blankToNull(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    return value.trim();
  }
}
