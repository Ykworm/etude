package com.etude.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.DateTimes;
import com.etude.server.common.ErrorCodes;
import com.etude.server.dto.LoginMethodPatchRequest;
import com.etude.server.dto.SettingsUpdateRequest;
import com.etude.server.dto.SyncConfigPatchRequest;
import com.etude.server.dto.SyncLogQuery;
import com.etude.server.dto.SyncRunRequest;
import com.etude.server.entity.DepartmentDO;
import com.etude.server.entity.DepartmentRow;
import com.etude.server.entity.LoginMethodDO;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.MemberRow;
import com.etude.server.entity.ProjectDO;
import com.etude.server.entity.SyncLogDO;
import com.etude.server.entity.TenantDO;
import com.etude.server.mapper.DepartmentMapper;
import com.etude.server.mapper.LoginMethodMapper;
import com.etude.server.mapper.MemberMapper;
import com.etude.server.mapper.ProjectMapper;
import com.etude.server.mapper.SyncLogMapper;
import com.etude.server.mapper.TenantMapper;
import com.etude.server.service.GatewayEntityService;
import com.etude.server.service.GatewayService;
import com.etude.server.service.OrgSettingsService;
import com.etude.server.service.TenantGuardService;
import com.etude.server.vo.LoginMethodListVO;
import com.etude.server.vo.LoginMethodVO;
import com.etude.server.vo.PageVO;
import com.etude.server.vo.SettingsVO;
import com.etude.server.vo.SyncConfigListVO;
import com.etude.server.vo.SyncConfigVO;
import com.etude.server.vo.SyncLogListVO;
import com.etude.server.vo.SyncLogVO;
import com.etude.server.vo.SyncSummaryVO;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class OrgSettingsServiceImpl implements OrgSettingsService {

  private static final Logger log = LoggerFactory.getLogger(OrgSettingsServiceImpl.class);

  private final TenantGuardService guard;
  private final LoginMethodMapper loginMethodMapper;
  private final SyncLogMapper syncLogMapper;
  private final TenantMapper tenantMapper;
  private final MemberMapper memberMapper;
  private final DepartmentMapper departmentMapper;
  private final ProjectMapper projectMapper;
  private final GatewayService gatewayService;
  private final GatewayEntityService gatewayEntityService;
  private final TransactionTemplate transactionTemplate;
  private final Set<String> runningSyncs = ConcurrentHashMap.newKeySet();

  public OrgSettingsServiceImpl(
      TenantGuardService guard,
      LoginMethodMapper loginMethodMapper,
      SyncLogMapper syncLogMapper,
      TenantMapper tenantMapper,
      MemberMapper memberMapper,
      DepartmentMapper departmentMapper,
      ProjectMapper projectMapper,
      GatewayService gatewayService,
      GatewayEntityService gatewayEntityService,
      TransactionTemplate transactionTemplate) {
    this.guard = guard;
    this.loginMethodMapper = loginMethodMapper;
    this.syncLogMapper = syncLogMapper;
    this.tenantMapper = tenantMapper;
    this.memberMapper = memberMapper;
    this.departmentMapper = departmentMapper;
    this.projectMapper = projectMapper;
    this.gatewayService = gatewayService;
    this.gatewayEntityService = gatewayEntityService;
    this.transactionTemplate = transactionTemplate;
  }

  /** 查询企业全部登录方式配置与开启数量。 */
  @Override
  public LoginMethodListVO listLoginMethods(String tenantId) {
    guard.requireConsoleAdmin(tenantId);
    List<LoginMethodDO> rows = ensureLoginMethods(tenantId);
    List<LoginMethodVO> items = new ArrayList<>();
    int enabledCount = 0;
    for (LoginMethodDO row : rows) {
      LoginMethodVO vo = toLoginMethodVO(row);
      items.add(vo);
      if (vo.enabled()) {
        enabledCount++;
      }
    }
    return new LoginMethodListVO(
        items, new PageVO(BizConstants.DEFAULT_PAGE, BizConstants.MEMBER_PAGE_SIZE, items.size()), enabledCount);
  }

  /** 开关指定登录方式（校验乐观锁且至少保留一种开启）。 */
  @Override
  public LoginMethodVO updateLoginMethod(
      String tenantId, String methodId, LoginMethodPatchRequest request) {
    guard.requireConsoleAdmin(tenantId);
    if (!BizConstants.LOGIN_METHODS.contains(methodId)) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "登录方式不存在");
    }
    List<LoginMethodDO> rows = ensureLoginMethods(tenantId);
    LoginMethodDO row = findRow(rows, methodId);
    if (row == null) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "登录方式不存在");
    }
    int oldVersion = row.getVersion() == null ? 1 : row.getVersion();
    if (request.getVersion() != null && !request.getVersion().equals(oldVersion)) {
      throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
    }
    boolean enabled = Boolean.TRUE.equals(request.getEnabled());
    if (!enabled) {
      long currentlyEnabled =
          rows.stream().filter(r -> Boolean.TRUE.equals(r.getEnabled())).count();
      if (Boolean.TRUE.equals(row.getEnabled()) && currentlyEnabled <= 1) {
        throw new BusinessException(
            ErrorCodes.VALIDATION_FAILED,
            422,
            "业务校验不通过",
            Map.of("reason", "至少保留一种登录方式，不能把最后一种也关掉"));
      }
    }
    transactionTemplate.executeWithoutResult(
        status -> {
          int updated =
              loginMethodMapper.update(
                  null,
                  new UpdateWrapper<LoginMethodDO>()
                      .eq("tenant_id", tenantId)
                      .eq("method_id", methodId)
                      .eq("version", oldVersion)
                      .set("enabled", enabled)
                      .set("version", oldVersion + 1));
          if (updated == 0) {
            throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
          }
        });
    return toLoginMethodVO(loginMethodMapper.selectOne(tenantId, methodId));
  }

  /** 查询企微与飞书组织架构同步配置列表。 */
  @Override
  public SyncConfigListVO listSyncConfig(String tenantId) {
    guard.requireConsoleAdmin(tenantId);
    List<LoginMethodDO> rows = ensureLoginMethods(tenantId);
    List<SyncConfigVO> items = new ArrayList<>();
    for (LoginMethodDO row : rows) {
      if (BizConstants.SYNC_METHODS.contains(row.getMethodId())) {
        items.add(toSyncConfigVO(row));
      }
    }
    return new SyncConfigListVO(
        items, new PageVO(BizConstants.DEFAULT_PAGE, BizConstants.MEMBER_PAGE_SIZE, items.size()));
  }

  /** 更新同步开关、同步范围与同步周期（校验部门名称存在性及乐观锁）。 */
  @Override
  public SyncConfigVO updateSyncConfig(String tenantId, SyncConfigPatchRequest request) {
    guard.requireConsoleAdmin(tenantId);
    String methodId = request.getMethodId().trim();
    if (!BizConstants.SYNC_METHODS.contains(methodId)) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "来源不存在");
    }
    List<LoginMethodDO> rows = ensureLoginMethods(tenantId);
    LoginMethodDO row = findRow(rows, methodId);
    if (row == null) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "来源不存在");
    }
    int oldVersion = row.getVersion() == null ? 1 : row.getVersion();
    if (request.getVersion() != null && !request.getVersion().equals(oldVersion)) {
      throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
    }
    if (request.getEnabled() == null && request.getRange() == null && request.getCron() == null) {
      throw fieldError("enabled", "没有可更新的字段");
    }
    boolean hasRange = request.getRange() != null;
    boolean hasCron = request.getCron() != null;
    if (hasRange != hasCron) {
      throw fieldError(hasRange ? "cron" : "range", "range 与 cron 需要同时提供");
    }
    String newRange = row.getSyncRange();
    String newCron = row.getSyncCron();
    if (hasRange) {
      newRange = request.getRange().trim();
      newCron = request.getCron().trim();
      if (!BizConstants.SYNC_RANGES.contains(newRange)) {
        throw fieldError("range", "range 取值不在允许集合内");
      }
      if (!BizConstants.SYNC_CRONS.contains(newCron)) {
        throw fieldError("cron", "cron 取值不在允许集合内");
      }
      validateRangeDepartments(tenantId, newRange);
    }
    boolean newEnabled =
        request.getEnabled() != null
            ? request.getEnabled()
            : Boolean.TRUE.equals(row.getSyncEnabled());
    final String finalRange = newRange;
    final String finalCron = newCron;
    transactionTemplate.executeWithoutResult(
        status -> {
          int updated =
              loginMethodMapper.update(
                  null,
                  new UpdateWrapper<LoginMethodDO>()
                      .eq("tenant_id", tenantId)
                      .eq("method_id", methodId)
                      .eq("version", oldVersion)
                      .set("sync_enabled", newEnabled)
                      .set("sync_range", finalRange)
                      .set("sync_cron", finalCron)
                      .set("version", oldVersion + 1));
          if (updated == 0) {
            throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
          }
        });
    return toSyncConfigVO(loginMethodMapper.selectOne(tenantId, methodId));
  }

  /** 按关键词、来源与结果分页查询同步日志。 */
  @Override
  public SyncLogListVO listSyncLogs(String tenantId, SyncLogQuery query) {
    guard.requireConsoleAdmin(tenantId);
    int page = pageOf(query.getPage(), "page");
    int pageSize = pageSizeOf(query.getPageSize(), BizConstants.MEMBER_PAGE_SIZE, "pageSize");
    String q = trimToNull(query.getQ());
    String source = trimToNull(query.getSource());
    if (source != null
        && !List.of(BizConstants.SOURCE_WECOM, BizConstants.SOURCE_FEISHU, BizConstants.SYNC_SOURCE_MANUAL)
            .contains(source)) {
      throw fieldError("source", "source 取值非法");
    }
    String result = trimToNull(query.getResult());
    if (result != null && !BizConstants.SYNC_RESULTS.contains(result)) {
      throw fieldError("result", "result 取值非法");
    }
    String sort = trimToNull(query.getSort());
    if (sort != null && !BizConstants.SORT_TIME.equals(sort)) {
      throw fieldError("sort", "sort 取值非法");
    }
    String order = trimToNull(query.getOrder());
    if (order == null) {
      order = BizConstants.ORDER_DESC;
    } else if (!BizConstants.ORDER_ASC.equals(order) && !BizConstants.ORDER_DESC.equals(order)) {
      throw fieldError("order", "order 只能取 asc / desc");
    }
    long total = syncLogMapper.countRows(tenantId, q, source, result);
    List<SyncLogDO> rows =
        syncLogMapper.listRows(
            tenantId, q, source, result, order, pageSize, (page - 1) * pageSize);
    List<SyncLogVO> items = new ArrayList<>();
    for (SyncLogDO row : rows) {
      items.add(
          new SyncLogVO(
              row.getId(),
              row.getSource(),
              DateTimes.formatDateTime(row.getSyncedAt()),
              row.getResult(),
              row.getAdded() == null ? 0 : row.getAdded(),
              row.getUpdated() == null ? 0 : row.getUpdated(),
              row.getDisabled() == null ? 0 : row.getDisabled(),
              row.getMessage()));
    }
    return new SyncLogListVO(items, new PageVO(page, pageSize, total));
  }

  /** 手动触发一次组织架构同步（带单进程并发互斥与同步记录落库）。 */
  @Override
  public SyncLogVO runSync(String tenantId, SyncRunRequest request) {
    guard.requireConsoleAdmin(tenantId);
    String methodId = request.getMethodId().trim();
    if (!BizConstants.SYNC_METHODS.contains(methodId)) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "来源不存在");
    }
    List<LoginMethodDO> rows = ensureLoginMethods(tenantId);
    LoginMethodDO row = findRow(rows, methodId);
    if (row == null) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "来源不存在");
    }
    String lockKey = tenantId + ":" + methodId;
    if (!runningSyncs.add(lockKey)) {
      throw new BusinessException(ErrorCodes.CONFLICT, 409, "同一来源已有同步在运行");
    }
    try {
      String name =
          BizConstants.METHOD_WECOM.equals(methodId)
              ? BizConstants.LOGIN_NAME_WECOM
              : BizConstants.LOGIN_NAME_FEISHU;
      // 本切片没有企业微信 / 飞书的凭据配置模型：外部接口不可达按 50301 返回，并留下一条同步记录
      String message = name + "接口不可达：未配置同步凭据";
      SyncLogDO syncLog = new SyncLogDO();
      syncLog.setId(generateSyncLogId());
      syncLog.setTenantId(tenantId);
      syncLog.setSource(methodId);
      syncLog.setSyncedAt(DateTimes.now());
      syncLog.setResult(BizConstants.SYNC_RESULT_PARTIAL);
      syncLog.setAdded(0);
      syncLog.setUpdated(0);
      syncLog.setDisabled(0);
      syncLog.setMessage(message);
      syncLogMapper.insert(syncLog);
      throw new BusinessException(ErrorCodes.DEPENDENCY_UNAVAILABLE, 503, message);
    } finally {
      runningSyncs.remove(lockKey);
    }
  }

  /** 查询企业基础设置。 */
  @Override
  public SettingsVO getSettings(String tenantId) {
    guard.requireConsoleAdmin(tenantId);
    return buildSettings(tenantId);
  }

  private SettingsVO buildSettings(String tenantId) {
    TenantDO tenant = guard.requireTenant(tenantId);
    MemberRow owner = memberMapper.selectOwnerRow(tenantId);
    String mark = tenant.getMark();
    if (mark == null || mark.isBlank()) {
      String name = tenant.getName() == null ? "" : tenant.getName();
      mark = name.isEmpty() ? "T" : name.substring(0, 1);
    }
    long memberCount = memberMapper.countMembers(tenantId);
    long departmentCount =
        departmentMapper.selectCount(new QueryWrapper<DepartmentDO>().eq("tenant_id", tenantId));
    long projectCount =
        projectMapper.selectCount(new QueryWrapper<ProjectDO>().eq("tenant_id", tenantId));
    int version = tenant.getVersion() == null ? 1 : tenant.getVersion();
    return new SettingsVO(
        tenant.getId(),
        tenant.getName(),
        mark,
        tenant.getStatus(),
        owner == null ? "" : owner.getName(),
        owner == null ? "" : owner.getAccount(),
        DateTimes.formatDate(tenant.getCreatedAt()),
        memberCount,
        departmentCount,
        projectCount,
        version);
  }

  /** 校验只读字段与乐观锁，先改网关 Customer 名称再落库（失败回滚网关）。 */
  @Override
  public SettingsVO updateSettings(String tenantId, SettingsUpdateRequest request) {
    guard.requireConsoleAdmin(tenantId);
    if (request.getId() != null) {
      throw fieldError("id", "只读字段不可修改");
    }
    if (request.getOwnerName() != null) {
      throw fieldError("ownerName", "只读字段不可修改");
    }
    if (request.getAdminAccount() != null) {
      throw fieldError("adminAccount", "只读字段不可修改");
    }
    if (request.getCreatedAt() != null) {
      throw fieldError("createdAt", "只读字段不可修改");
    }
    if (request.getStatus() != null) {
      throw fieldError("status", "只读字段不可修改");
    }
    TenantDO tenant = guard.requireTenant(tenantId);
    guard.requireTenantActive(tenant);
    String name = request.getName().trim();
    if (name.isEmpty()) {
      throw fieldError("name", "企业名称不能为空");
    }
    if (name.length() > BizConstants.TENANT_NAME_MAX_LENGTH) {
      throw fieldError("name", "企业名称不能超过 80 个字符");
    }
    String mark = request.getMark().trim();
    if (mark.isEmpty() || mark.length() > BizConstants.MARK_MAX_LENGTH) {
      throw fieldError("mark", "企业标识需要 1～4 个字符");
    }
    int oldVersion = tenant.getVersion() == null ? 1 : tenant.getVersion();
    if (request.getVersion() != null && !request.getVersion().equals(oldVersion)) {
      throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
    }
    String customerId = gatewayEntityService.ensureCustomerId(tenant);
    // ① 先在 Bifrost 改 Customer 名称（企业名在网关侧的投影）
    gatewayService.updateCustomer(customerId, name);
    try {
      // ② 本地事务写企业名称与标识；失败把网关的 Customer 名改回旧值
      transactionTemplate.executeWithoutResult(
          status -> {
            int updated =
                tenantMapper.update(
                    null,
                    new UpdateWrapper<TenantDO>()
                        .eq("id", tenantId)
                        .eq("version", oldVersion)
                        .set("name", name)
                        .set("mark", mark)
                        .set("version", oldVersion + 1));
            if (updated == 0) {
              throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
            }
          });
    } catch (RuntimeException e) {
      try {
        gatewayService.updateCustomer(customerId, tenant.getName());
      } catch (RuntimeException rollbackError) {
        log.warn("gateway rollback after settings update failed: tenant={}", tenantId);
      }
      throw e;
    }
    return buildSettings(tenantId);
  }

  /** 确保租户的三条默认登录方式行（password/wecom/feishu）已初始化。 */
  private List<LoginMethodDO> ensureLoginMethods(String tenantId) {
    List<LoginMethodDO> rows = loginMethodMapper.listByTenant(tenantId);
    Set<String> existing = new HashSet<>();
    for (LoginMethodDO row : rows) {
      existing.add(row.getMethodId());
    }
    boolean inserted = false;
    for (String methodId : BizConstants.LOGIN_METHODS) {
      if (existing.contains(methodId)) {
        continue;
      }
      LoginMethodDO row = new LoginMethodDO();
      row.setTenantId(tenantId);
      row.setMethodId(methodId);
      row.setEnabled(BizConstants.METHOD_PASSWORD.equals(methodId));
      row.setSyncEnabled(false);
      if (BizConstants.SYNC_METHODS.contains(methodId)) {
        row.setSyncRange(BizConstants.SYNC_RANGE_ALL);
        row.setSyncCron(BizConstants.SYNC_CRON_MANUAL);
      }
      row.setVersion(1);
      try {
        loginMethodMapper.insert(row);
        inserted = true;
      } catch (DuplicateKeyException ignored) {
        // 并发插入时忽略，重新查一次即可
      }
    }
    if (inserted) {
      return loginMethodMapper.listByTenant(tenantId);
    }
    return rows;
  }

  private LoginMethodDO findRow(List<LoginMethodDO> rows, String methodId) {
    for (LoginMethodDO row : rows) {
      if (methodId.equals(row.getMethodId())) {
        return row;
      }
    }
    return null;
  }

  private void validateRangeDepartments(String tenantId, String range) {
    if (BizConstants.SYNC_RANGE_ALL.equals(range)) {
      return;
    }
    String text = range.startsWith("仅") ? range.substring(1) : range;
    Set<String> deptNames = new HashSet<>();
    for (DepartmentRow dept : departmentMapper.listRows(tenantId)) {
      deptNames.add(dept.getName());
    }
    for (String part : text.split("、")) {
      String name = part.trim();
      if (!name.isEmpty() && !deptNames.contains(name)) {
        throw new BusinessException(
            ErrorCodes.VALIDATION_FAILED,
            422,
            "业务校验不通过",
            Map.of("reason", "范围里的部门在本企业找不到：" + name));
      }
    }
  }

  private LoginMethodVO toLoginMethodVO(LoginMethodDO row) {
    String methodId = row.getMethodId();
    String name;
    String description;
    if (BizConstants.METHOD_PASSWORD.equals(methodId)) {
      name = BizConstants.LOGIN_NAME_PASSWORD;
      description = BizConstants.LOGIN_DESC_PASSWORD;
    } else if (BizConstants.METHOD_WECOM.equals(methodId)) {
      name = BizConstants.LOGIN_NAME_WECOM;
      description = BizConstants.LOGIN_DESC_SYNC;
    } else {
      name = BizConstants.LOGIN_NAME_FEISHU;
      description = BizConstants.LOGIN_DESC_SYNC;
    }
    SyncSummaryVO sync = null;
    if (!BizConstants.METHOD_PASSWORD.equals(methodId)) {
      sync =
          new SyncSummaryVO(
              Boolean.TRUE.equals(row.getSyncEnabled()),
              row.getSyncRange(),
              row.getSyncCron(),
              DateTimes.formatDateTime(row.getLastSyncAt()));
    }
    int version = row.getVersion() == null ? 1 : row.getVersion();
    return new LoginMethodVO(
        methodId, name, description, Boolean.TRUE.equals(row.getEnabled()), sync, version);
  }

  private SyncConfigVO toSyncConfigVO(LoginMethodDO row) {
    String name =
        BizConstants.METHOD_WECOM.equals(row.getMethodId())
            ? BizConstants.LOGIN_NAME_WECOM
            : BizConstants.LOGIN_NAME_FEISHU;
    int version = row.getVersion() == null ? 1 : row.getVersion();
    return new SyncConfigVO(
        row.getMethodId(),
        name,
        Boolean.TRUE.equals(row.getSyncEnabled()),
        row.getSyncRange(),
        row.getSyncCron(),
        DateTimes.formatDateTime(row.getLastSyncAt()),
        version);
  }

  private static String generateSyncLogId() {
    return BizConstants.SYNC_LOG_ID_PREFIX
        + UUID.randomUUID()
            .toString()
            .replace("-", "")
            .substring(0, BizConstants.GENERATED_ID_LENGTH)
            .toUpperCase();
  }

  private static int pageOf(Integer page, String field) {
    if (page == null) {
      return BizConstants.DEFAULT_PAGE;
    }
    if (page < 1) {
      throw fieldError(field, "page 必须大于等于 1");
    }
    return page;
  }

  private static int pageSizeOf(Integer pageSize, int defaultSize, String field) {
    if (pageSize == null) {
      return defaultSize;
    }
    if (pageSize < 1 || pageSize > BizConstants.MAX_PAGE_SIZE) {
      throw fieldError(field, "pageSize 超出范围（1-" + BizConstants.MAX_PAGE_SIZE + "）");
    }
    return pageSize;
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
}
