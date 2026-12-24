package com.etude.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.DateTimes;
import com.etude.server.common.ErrorCodes;
import com.etude.server.dto.DepartmentCreateRequest;
import com.etude.server.dto.DepartmentQuotaRequest;
import com.etude.server.dto.DepartmentUpdateRequest;
import com.etude.server.entity.DepartmentDO;
import com.etude.server.entity.DepartmentRow;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.TenantDO;
import com.etude.server.mapper.DepartmentMapper;
import com.etude.server.mapper.MemberMapper;
import com.etude.server.mapper.ProjectMapper;
import com.etude.server.service.DepartmentService;
import com.etude.server.service.GatewayEntityService;
import com.etude.server.service.GatewayNotFoundException;
import com.etude.server.service.GatewayService;
import com.etude.server.service.IdempotencyService;
import com.etude.server.service.TenantGuardService;
import com.etude.server.vo.DepartmentListVO;
import com.etude.server.vo.DepartmentQuotaVO;
import com.etude.server.vo.DepartmentVO;
import com.etude.server.vo.PageVO;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class DepartmentServiceImpl implements DepartmentService {

  private static final Logger log = LoggerFactory.getLogger(DepartmentServiceImpl.class);

  private final TenantGuardService guard;
  private final DepartmentMapper departmentMapper;
  private final MemberMapper memberMapper;
  private final ProjectMapper projectMapper;
  private final GatewayService gatewayService;
  private final GatewayEntityService gatewayEntityService;
  private final IdempotencyService idempotencyService;
  private final TransactionTemplate transactionTemplate;

  public DepartmentServiceImpl(
      TenantGuardService guard,
      DepartmentMapper departmentMapper,
      MemberMapper memberMapper,
      ProjectMapper projectMapper,
      GatewayService gatewayService,
      GatewayEntityService gatewayEntityService,
      IdempotencyService idempotencyService,
      TransactionTemplate transactionTemplate) {
    this.guard = guard;
    this.departmentMapper = departmentMapper;
    this.memberMapper = memberMapper;
    this.projectMapper = projectMapper;
    this.gatewayService = gatewayService;
    this.gatewayEntityService = gatewayEntityService;
    this.idempotencyService = idempotencyService;
    this.transactionTemplate = transactionTemplate;
  }

  /** 查询企业下全部门列表。 */
  @Override
  public DepartmentListVO listDepartments(String tenantId) {
    guard.requireConsoleAdmin(tenantId);
    List<DepartmentRow> rows = departmentMapper.listRows(tenantId);
    List<DepartmentVO> items = new ArrayList<>();
    for (DepartmentRow row : rows) {
      items.add(toDepartmentVO(row, null));
    }
    return new DepartmentListVO(
        items,
        new PageVO(BizConstants.DEFAULT_PAGE, BizConstants.DEFAULT_PAGE_SIZE, items.size()));
  }

  /** 查询单个部门详情（含乐观锁版本号）。 */
  @Override
  public DepartmentVO getDepartment(String tenantId, String departmentId) {
    guard.requireConsoleAdmin(tenantId);
    guard.requireDepartment(tenantId, departmentId);
    DepartmentRow row = departmentMapper.selectRow(tenantId, departmentId);
    if (row == null) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "部门不存在");
    }
    return toDepartmentVO(row, row.getVersion());
  }

  /** 从网关 Team 读取部门月度额度与本月已用量。 */
  @Override
  public DepartmentQuotaVO getQuota(String tenantId, String departmentId) {
    guard.requireConsoleAdmin(tenantId);
    DepartmentDO department = guard.requireDepartment(tenantId, departmentId);
    String teamId = blankToNull(department.getGatewayTeamId());
    if (teamId == null) {
      return emptyQuota(departmentId);
    }
    GatewayService.GatewayTeam team;
    try {
      team = gatewayService.getTeam(teamId);
    } catch (GatewayNotFoundException e) {
      return emptyQuota(departmentId);
    }
    if (!team.quotaConfigured()) {
      return emptyQuota(departmentId);
    }
    long quota = team.tokenMaxLimit();
    long used = team.currentUsage();
    return buildQuota(teamId, departmentId, DateTimes.currentPeriod(), quota, used);
  }

  /** 幂等创建部门。 */
  @Override
  public DepartmentVO createDepartment(
      String tenantId, DepartmentCreateRequest request, String idempotencyKey) {
    MemberDO acting = guard.requireConsoleAdmin(tenantId);
    return idempotencyService.execute(
        "department-create:" + tenantId + ":" + acting.getId(),
        idempotencyKey,
        () -> doCreateDepartment(tenantId, request));
  }

  /** 校验部门名称与负责人，先建网关 Team 再落库（失败补偿删除 Team）。 */
  private DepartmentVO doCreateDepartment(String tenantId, DepartmentCreateRequest request) {
    TenantDO tenant = guard.requireTenant(tenantId);
    guard.requireTenantActive(tenant);
    String name = request.getName() == null ? "" : request.getName().trim();
    if (name.isEmpty()) {
      throw fieldError("name", "部门名称不能为空");
    }
    if (name.length() > BizConstants.DEPARTMENT_NAME_MAX_LENGTH) {
      throw fieldError("name", "部门名称不能超过 30 个字符");
    }
    if (departmentMapper.countByName(tenantId, name, null) > 0) {
      throw new BusinessException(
          ErrorCodes.CONFLICT, 409, "已经有同名部门", Map.of("field", "name"));
    }
    String leadMemberId = trimToNull(request.getLeadMemberId());
    if (leadMemberId != null) {
      validateLead(tenantId, leadMemberId);
    }
    String customerId = gatewayEntityService.ensureCustomerId(tenant);
    GatewayService.GatewayTeam team = gatewayService.createTeam(name, customerId);
    String departmentId = generateDepartmentId();
    OffsetDateTime now = DateTimes.now();
    try {
      transactionTemplate.executeWithoutResult(
          status -> {
            DepartmentDO department = new DepartmentDO();
            department.setId(departmentId);
            department.setTenantId(tenantId);
            department.setName(name);
            department.setLeadMemberId(leadMemberId);
            department.setVersion(1);
            department.setGatewayTeamId(team.id());
            department.setCreatedAt(now);
            departmentMapper.insert(department);
          });
    } catch (DuplicateKeyException e) {
      cleanupGatewayTeam(team.id());
      throw new BusinessException(
          ErrorCodes.CONFLICT, 409, "已经有同名部门", Map.of("field", "name"));
    } catch (RuntimeException e) {
      cleanupGatewayTeam(team.id());
      throw e;
    }
    DepartmentRow row = departmentMapper.selectRow(tenantId, departmentId);
    return toDepartmentVO(row, 1);
  }

  /** 幂等更新部门信息。 */
  @Override
  public DepartmentVO updateDepartment(
      String tenantId, String departmentId, DepartmentUpdateRequest request, String idempotencyKey) {
    MemberDO acting = guard.requireConsoleAdmin(tenantId);
    return idempotencyService.execute(
        "department-update:" + tenantId + ":" + acting.getId() + ":" + departmentId,
        idempotencyKey,
        () -> doUpdateDepartment(tenantId, departmentId, request));
  }

  /** 校验乐观锁并先改网关 Team 再落库，落库失败回滚网关名称。 */
  private DepartmentVO doUpdateDepartment(
      String tenantId, String departmentId, DepartmentUpdateRequest request) {
    TenantDO tenant = guard.requireTenant(tenantId);
    guard.requireTenantActive(tenant);
    DepartmentDO department = guard.requireDepartment(tenantId, departmentId);
    if (request.getName() == null && request.getLeadMemberId() == null) {
      throw fieldError("name", "没有可更新的字段");
    }
    int oldVersion = department.getVersion() == null ? 1 : department.getVersion();
    if (request.getVersion() != null && !request.getVersion().equals(oldVersion)) {
      throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
    }
    String newName = department.getName();
    if (request.getName() != null) {
      String trimmed = request.getName().trim();
      if (trimmed.isEmpty()) {
        throw fieldError("name", "部门名称不能为空");
      }
      if (trimmed.length() > BizConstants.DEPARTMENT_NAME_MAX_LENGTH) {
        throw fieldError("name", "部门名称不能超过 30 个字符");
      }
      if (!trimmed.equals(newName)) {
        if (departmentMapper.countByName(tenantId, trimmed, departmentId) > 0) {
          throw new BusinessException(
              ErrorCodes.CONFLICT, 409, "已经有同名部门", Map.of("field", "name"));
        }
        newName = trimmed;
      }
    }
    String newLead = department.getLeadMemberId();
    if (request.getLeadMemberId() != null) {
      String trimmed = request.getLeadMemberId().trim();
      if (trimmed.isEmpty()) {
        newLead = null;
      } else {
        validateLead(tenantId, trimmed);
        newLead = trimmed;
      }
    }
    String teamId = gatewayEntityService.ensureTeamId(department);
    // 只改负责人时也走同一条顺序：先改网关 Team 名（值不变就保持原名）
    gatewayService.updateTeam(teamId, newName, null);
    final String finalName = newName;
    final String finalLead = newLead;
    try {
      transactionTemplate.executeWithoutResult(
          status -> {
            int updated =
                departmentMapper.update(
                    null,
                    new UpdateWrapper<DepartmentDO>()
                        .eq("id", departmentId)
                        .eq("version", oldVersion)
                        .set("name", finalName)
                        .set("lead_member_id", finalLead)
                        .set("version", oldVersion + 1));
            if (updated == 0) {
              throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
            }
          });
    } catch (RuntimeException e) {
      try {
        gatewayService.updateTeam(teamId, department.getName(), null);
      } catch (RuntimeException rollbackError) {
        log.warn("gateway rollback after department update failed: department={}", departmentId);
      }
      throw e;
    }
    DepartmentRow row = departmentMapper.selectRow(tenantId, departmentId);
    return toDepartmentVO(row, row.getVersion());
  }

  /** 校验部门下无成员且无挂靠项目后，先删本地再删网关 Team。 */
  @Override
  public void deleteDepartment(String tenantId, String departmentId) {
    guard.requireConsoleAdmin(tenantId);
    TenantDO tenant = guard.requireTenant(tenantId);
    guard.requireTenantActive(tenant);
    DepartmentDO department = guard.requireDepartment(tenantId, departmentId);
    DepartmentRow row = departmentMapper.selectRow(tenantId, departmentId);
    long memberCount = row == null || row.getMemberCount() == null ? 0L : row.getMemberCount();
    if (memberCount > 0) {
      throw new BusinessException(
          ErrorCodes.CONFLICT, 409, "部门下还有成员，不能删除", Map.of("memberCount", memberCount));
    }
    long projectCount = projectMapper.countByDept(tenantId, departmentId);
    if (projectCount > 0) {
      throw new BusinessException(
          ErrorCodes.VALIDATION_FAILED,
          422,
          "部门下还挂着线上项目，不能删除",
          Map.of("projectCount", projectCount));
    }
    String teamId = blankToNull(department.getGatewayTeamId());
    // 撤销类顺序：① 本地事务删除部门；② 删网关 Team（失败也不恢复本地，由对账任务重试）
    transactionTemplate.executeWithoutResult(
        status -> departmentMapper.deleteById(departmentId));
    if (teamId != null) {
      gatewayService.deleteTeam(teamId);
    }
  }

  /** 调整部门月度额度，校验不低于已用且不超企业未分配余额后写入网关 Team。 */
  @Override
  public DepartmentQuotaVO updateQuota(
      String tenantId, String quotaId, DepartmentQuotaRequest request) {
    guard.requireConsoleAdmin(tenantId);
    TenantDO tenant = guard.requireTenant(tenantId);
    guard.requireTenantActive(tenant);
    DepartmentDO department = resolveQuotaDepartment(tenantId, quotaId);
    int departmentVersion = department.getVersion() == null ? 1 : department.getVersion();
    if (request.getVersion() != null && !request.getVersion().equals(departmentVersion)) {
      throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
    }
    String teamId = gatewayEntityService.ensureTeamId(department);
    GatewayService.GatewayTeam team = gatewayService.getTeam(teamId);
    long used = team.currentUsage();
    if (request.getTokenQuota() < used) {
      throw new BusinessException(
          ErrorCodes.QUOTA_BELOW_USAGE, 422, "额度不能低于已用", Map.of("usedTokens", used));
    }
    assertWithinEnterpriseQuota(tenantId, department, request.getTokenQuota());
    GatewayService.GatewayTeam updated =
        gatewayService.updateTeam(teamId, null, request.getTokenQuota());
    long quota =
        updated.tokenMaxLimit() != null ? updated.tokenMaxLimit() : request.getTokenQuota();
    long usedNow = updated.currentUsage();
    return buildQuota(teamId, department.getId(), request.getPeriod(), quota, usedNow);
  }

  /** 校验新部门额度不超过企业上限减去其他部门额度之和。 */
  private void assertWithinEnterpriseQuota(String tenantId, DepartmentDO department, long newQuota) {
    TenantDO tenant = guard.requireTenant(tenantId);
    String customerId =
        tenant.getGatewayCustomerId() == null || tenant.getGatewayCustomerId().isBlank()
            ? null
            : tenant.getGatewayCustomerId();
    if (customerId == null) {
      return;
    }
    GatewayService.GatewayCustomer customer = gatewayService.getCustomer(customerId);
    if (customer == null || !customer.quotaConfigured() || customer.tokenMaxLimit() == null) {
      return;
    }
    long others = 0L;
    for (DepartmentRow row : departmentMapper.listRows(tenantId)) {
      if (department.getId().equals(row.getId())) {
        continue;
      }
      others += readDepartmentQuota(row.getGatewayTeamId());
    }
    long remain = customer.tokenMaxLimit() - others;
    if (newQuota > remain) {
      throw new BusinessException(
          ErrorCodes.QUOTA_EXCEEDED,
          422,
          "超出企业未分配余额",
          Map.of("remainForDept", Math.max(remain, 0L), "enterpriseQuota", customer.tokenMaxLimit()));
    }
  }

  private long readDepartmentQuota(String teamId) {
    if (teamId == null || teamId.isBlank()) {
      return 0L;
    }
    GatewayService.GatewayTeam team;
    try {
      team = gatewayService.getTeam(teamId);
    } catch (GatewayNotFoundException e) {
      return 0L;
    }
    if (team == null || !team.quotaConfigured() || team.tokenMaxLimit() == null) {
      return 0L;
    }
    return team.tokenMaxLimit();
  }

  /** 支持按部门 ID、Q- 编号或网关 Team ID 解析对应部门。 */
  private DepartmentDO resolveQuotaDepartment(String tenantId, String quotaId) {
    DepartmentDO byId = departmentMapper.selectById(quotaId);
    if (byId != null) {
      if (!tenantId.equals(byId.getTenantId())) {
        throw new BusinessException(ErrorCodes.TENANT_MISMATCH, 404, "部门或额度不属于本企业");
      }
      return byId;
    }
    if (quotaId != null && quotaId.startsWith(BizConstants.DEPARTMENT_QUOTA_ID_PREFIX)) {
      String departmentId =
          BizConstants.DEPARTMENT_ID_PREFIX
              + quotaId.substring(BizConstants.DEPARTMENT_QUOTA_ID_PREFIX.length());
      DepartmentDO byQuotaId = departmentMapper.selectById(departmentId);
      if (byQuotaId != null) {
        if (!tenantId.equals(byQuotaId.getTenantId())) {
          throw new BusinessException(ErrorCodes.TENANT_MISMATCH, 404, "部门或额度不属于本企业");
        }
        return byQuotaId;
      }
    }
    DepartmentRow byTeam = departmentMapper.selectRowByGatewayTeamId(tenantId, quotaId);
    if (byTeam == null) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "额度不存在");
    }
    DepartmentDO department = departmentMapper.selectById(byTeam.getId());
    if (department == null) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "额度不存在");
    }
    return department;
  }

  private void validateLead(String tenantId, String leadMemberId) {
    MemberDO lead = memberMapper.selectById(leadMemberId);
    if (lead == null || !tenantId.equals(lead.getTenantId())) {
      throw new BusinessException(ErrorCodes.TENANT_MISMATCH, 404, "负责人不属于本企业");
    }
    if (BizConstants.MEMBER_STATUS_DISABLED.equals(lead.getStatus())) {
      throw fieldError("leadMemberId", "负责人不能是已停用成员");
    }
  }

  private DepartmentVO toDepartmentVO(DepartmentRow row, Integer version) {
    long memberCount = row.getMemberCount() == null ? 0L : row.getMemberCount();
    return new DepartmentVO(
        row.getId(),
        row.getName(),
        row.getLeadMemberId(),
        row.getLeadName(),
        row.getLeadRole(),
        memberCount,
        DateTimes.formatDate(row.getCreatedAt()),
        version);
  }

  private DepartmentQuotaVO emptyQuota(String departmentId) {
    return new DepartmentQuotaVO(
        "", departmentId, DateTimes.currentPeriod(), 0L, 0L, 0L, 0.0);
  }

  private DepartmentQuotaVO buildQuota(
      String id, String departmentId, String period, long quota, long used) {
    long remaining = Math.max(quota - used, 0L);
    double percent = quota > 0 ? Math.round(used * 1000.0 / quota) / 10.0 : 0.0;
    return new DepartmentQuotaVO(id, departmentId, period, quota, used, remaining, percent);
  }

  private void cleanupGatewayTeam(String teamId) {
    try {
      gatewayService.deleteTeam(teamId);
    } catch (RuntimeException e) {
      log.warn("gateway team cleanup failed: {}", teamId);
    }
  }

  private static String generateDepartmentId() {
    return BizConstants.DEPARTMENT_ID_PREFIX
        + UUID.randomUUID()
            .toString()
            .replace("-", "")
            .substring(0, BizConstants.GENERATED_ID_LENGTH)
            .toUpperCase();
  }

  private static BusinessException fieldError(String field, String message) {
    return new BusinessException(ErrorCodes.BAD_REQUEST, 400, message, Map.of("field", field));
  }

  private static String trimToNull(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private static String blankToNull(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    return value;
  }
}
