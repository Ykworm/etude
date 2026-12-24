package com.tako.server.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.tako.server.common.BizConstants;
import com.tako.server.common.BusinessException;
import com.tako.server.common.DateTimes;
import com.tako.server.common.ErrorCodes;
import com.tako.server.common.TabularImportParser;
import com.tako.server.dto.AdminAppointRequest;
import com.tako.server.dto.MemberCreateRequest;
import com.tako.server.dto.MemberDepartmentRequest;
import com.tako.server.dto.MemberListQuery;
import com.tako.server.entity.DepartmentDO;
import com.tako.server.entity.MemberDO;
import com.tako.server.entity.MemberProjectRow;
import com.tako.server.entity.MemberRow;
import com.tako.server.entity.SyncLogDO;
import com.tako.server.entity.TenantDO;
import com.tako.server.entity.VirtualKeyDO;
import com.tako.server.mapper.DepartmentMapper;
import com.tako.server.mapper.MemberMapper;
import com.tako.server.mapper.ProjectMapper;
import com.tako.server.mapper.SyncLogMapper;
import com.tako.server.mapper.TenantMapper;
import com.tako.server.mapper.VirtualKeyMapper;
import com.tako.server.service.GatewayEntityService;
import com.tako.server.service.GatewayNotFoundException;
import com.tako.server.service.GatewayService;
import com.tako.server.service.IdempotencyService;
import com.tako.server.service.MemberAdminService;
import com.tako.server.service.ProviderAccessSyncService;
import com.tako.server.service.TenantGuardService;
import com.tako.server.vo.AdminListVO;
import com.tako.server.vo.AdminOwnerVO;
import com.tako.server.vo.DeputyListVO;
import com.tako.server.vo.DeputyVO;
import com.tako.server.vo.ImportFailedItemVO;
import com.tako.server.vo.ImportItemVO;
import com.tako.server.vo.ImportResultVO;
import com.tako.server.vo.MemberListVO;
import com.tako.server.vo.MemberProjectListVO;
import com.tako.server.vo.MemberProjectVO;
import com.tako.server.vo.MemberUsageVO;
import com.tako.server.vo.MemberVO;
import com.tako.server.vo.PageVO;
import com.tako.server.vo.UsageDayVO;
import com.tako.server.vo.UsageModelVO;
import com.tako.server.vo.VirtualKeyVO;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

@Service
public class MemberAdminServiceImpl implements MemberAdminService {

  private static final Logger log = LoggerFactory.getLogger(MemberAdminServiceImpl.class);
  private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

  private final TenantGuardService guard;
  private final MemberMapper memberMapper;
  private final TenantMapper tenantMapper;
  private final DepartmentMapper departmentMapper;
  private final VirtualKeyMapper virtualKeyMapper;
  private final ProjectMapper projectMapper;
  private final SyncLogMapper syncLogMapper;
  private final GatewayService gatewayService;
  private final GatewayEntityService gatewayEntityService;
  private final PasswordEncoder passwordEncoder;
  private final TransactionTemplate transactionTemplate;
  private final IdempotencyService idempotencyService;
  private final ProviderAccessSyncService providerAccessSyncService;

  public MemberAdminServiceImpl(
      TenantGuardService guard,
      MemberMapper memberMapper,
      TenantMapper tenantMapper,
      DepartmentMapper departmentMapper,
      VirtualKeyMapper virtualKeyMapper,
      ProjectMapper projectMapper,
      SyncLogMapper syncLogMapper,
      GatewayService gatewayService,
      GatewayEntityService gatewayEntityService,
      PasswordEncoder passwordEncoder,
      TransactionTemplate transactionTemplate,
      IdempotencyService idempotencyService,
      ProviderAccessSyncService providerAccessSyncService) {
    this.guard = guard;
    this.memberMapper = memberMapper;
    this.tenantMapper = tenantMapper;
    this.departmentMapper = departmentMapper;
    this.virtualKeyMapper = virtualKeyMapper;
    this.projectMapper = projectMapper;
    this.syncLogMapper = syncLogMapper;
    this.gatewayService = gatewayService;
    this.gatewayEntityService = gatewayEntityService;
    this.passwordEncoder = passwordEncoder;
    this.transactionTemplate = transactionTemplate;
    this.idempotencyService = idempotencyService;
    this.providerAccessSyncService = providerAccessSyncService;
  }

  @Override
  public MemberListVO listMembers(String tenantId, MemberListQuery query) {
    guard.requireConsoleAdmin(tenantId);
    int page = pageOf(query.getPage(), "page");
    int pageSize = pageSizeOf(query.getPageSize(), BizConstants.MEMBER_PAGE_SIZE, "pageSize");
    String status = trimToNull(query.getStatus());
    if (status != null && !BizConstants.MEMBER_STATUSES.contains(status)) {
      throw fieldError("status", "status 取值非法");
    }
    String role = trimToNull(query.getRole());
    if (role != null && !BizConstants.TENANT_ROLES.contains(role)) {
      throw fieldError("role", "role 取值非法");
    }
    String sort = trimToNull(query.getSort());
    if (sort == null) {
      sort = BizConstants.SORT_CREATED_AT;
    } else if (!List.of(
            BizConstants.SORT_CREATED_AT,
            BizConstants.SORT_NAME,
            BizConstants.SORT_ACCOUNT,
            BizConstants.SORT_LAST_LOGIN_AT)
        .contains(sort)) {
      throw fieldError("sort", "sort 取值非法");
    }
    String order = trimToNull(query.getOrder());
    if (order == null) {
      order = BizConstants.ORDER_DESC;
    } else if (!BizConstants.ORDER_ASC.equals(order) && !BizConstants.ORDER_DESC.equals(order)) {
      throw fieldError("order", "order 只能取 asc / desc");
    }
    String deptId = trimToNull(query.getDeptId());
    if (deptId != null) {
      DepartmentDO dept = departmentMapper.selectById(deptId);
      if (dept == null) {
        throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "部门不存在");
      }
      if (!tenantId.equals(dept.getTenantId())) {
        throw new BusinessException(ErrorCodes.TENANT_MISMATCH, 404, "部门不属于本企业");
      }
    }
    String q = trimToNull(query.getQ());
    long total = memberMapper.countRows(tenantId, q, deptId, status, role);
    List<MemberRow> rows =
        memberMapper.listRows(
            tenantId,
            q,
            deptId,
            status,
            role,
            sort,
            order,
            pageSize,
            (page - 1) * pageSize);
    List<MemberVO> items = new ArrayList<>();
    for (MemberRow row : rows) {
      items.add(toMemberVO(row, null, null, null));
    }
    return new MemberListVO(items, new PageVO(page, pageSize, total));
  }

  @Override
  public MemberVO getMember(String tenantId, String memberId) {
    guard.requireConsoleAdmin(tenantId);
    MemberDO member = requireMember(tenantId, memberId);
    MemberRow row = memberMapper.selectRow(tenantId, memberId);
    if (row == null) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "成员不存在");
    }
    MemberUsageVO usage = buildUsage(member, row);
    return toMemberVO(row, null, row.getVersion(), usage);
  }

  @Override
  public MemberProjectListVO listMemberProjects(String tenantId, String memberId) {
    guard.requireConsoleAdmin(tenantId);
    requireMember(tenantId, memberId);
    List<MemberProjectRow> rows = projectMapper.listForMemberInTenant(tenantId, memberId);
    List<MemberProjectVO> items = new ArrayList<>();
    for (MemberProjectRow row : rows) {
      items.add(
          new MemberProjectVO(
              row.getId(),
              row.getName(),
              blankToNull(row.getDeptId()),
              blankToNull(row.getDeptName()),
              row.getRole()));
    }
    return new MemberProjectListVO(
        items, new PageVO(BizConstants.DEFAULT_PAGE, BizConstants.DEFAULT_PAGE_SIZE, items.size()));
  }

  @Override
  public MemberVO createMember(String tenantId, MemberCreateRequest request, String idempotencyKey) {
    MemberDO acting = guard.requireConsoleAdmin(tenantId);
    return idempotencyService.execute(
        "member-create:" + tenantId + ":" + acting.getId(),
        idempotencyKey,
        () -> {
          TenantDO tenant = guard.requireTenant(tenantId);
          guard.requireTenantActive(tenant);
          String email = trimToNull(request.getEmail());
          if (email != null && !EMAIL_PATTERN.matcher(email).matches()) {
            throw fieldError("email", "邮箱格式不正确");
          }
          return provisionMember(
              tenant,
              request.getName().trim(),
              request.getAccount().trim(),
              email,
              trimToNull(request.getDeptId()),
              BizConstants.SOURCE_MANUAL);
        });
  }

  @Override
  public MemberVO deactivateMember(String tenantId, String memberId, String idempotencyKey) {
    MemberDO acting = guard.requireConsoleAdmin(tenantId);
    return idempotencyService.execute(
        "member-deactivate:" + tenantId + ":" + acting.getId() + ":" + memberId,
        idempotencyKey,
        () -> doDeactivate(tenantId, memberId));
  }

  private MemberVO doDeactivate(String tenantId, String memberId) {
    TenantDO tenant = guard.requireTenant(tenantId);
    guard.requireTenantActive(tenant);
    MemberDO member = requireMember(tenantId, memberId);
    if (BizConstants.ROLE_OWNER.equals(member.getRole())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "主管理员不可停用");
    }
    if (BizConstants.MEMBER_STATUS_DISABLED.equals(member.getStatus())) {
      throw new BusinessException(
          ErrorCodes.TARGET_STATUS_INVALID,
          422,
          "目标状态不合法",
          Map.of("reason", "成员已是已停用"));
    }
    if (BizConstants.MEMBER_STATUS_ACTIVE.equals(member.getStatus())) {
      int oldVersion = member.getVersion() == null ? 1 : member.getVersion();
      transactionTemplate.executeWithoutResult(
          status -> {
            int updated =
                memberMapper.update(
                    null,
                    new UpdateWrapper<MemberDO>()
                        .eq("id", memberId)
                        .eq("version", oldVersion)
                        .set("status", BizConstants.MEMBER_STATUS_SUSPENDING)
                        .set("version", oldVersion + 1));
            if (updated == 0) {
              throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
            }
            VirtualKeyDO vk = virtualKeyMapper.selectById(memberId);
            if (vk == null) {
              OffsetDateTime now = DateTimes.now();
              VirtualKeyDO created = new VirtualKeyDO();
              created.setMemberId(memberId);
              created.setTenantId(tenantId);
              created.setName(virtualKeyName(tenantId, memberId));
              created.setStatus(BizConstants.VK_STATUS_SUSPENDING);
              created.setCreatedAt(now);
              created.setExpiresAt(now.plusMonths(BizConstants.VIRTUAL_KEY_VALID_MONTHS));
              virtualKeyMapper.insert(created);
            } else {
              virtualKeyMapper.update(
                  null,
                  new UpdateWrapper<VirtualKeyDO>()
                      .eq("member_id", memberId)
                      .set("status", BizConstants.VK_STATUS_SUSPENDING));
            }
          });
    }
    revokeTokens(memberId);

    VirtualKeyDO vk = virtualKeyMapper.selectById(memberId);
    if (vk == null) {
      OffsetDateTime now = DateTimes.now();
      vk = new VirtualKeyDO();
      vk.setMemberId(memberId);
      vk.setTenantId(tenantId);
      vk.setName(virtualKeyName(tenantId, memberId));
      vk.setStatus(BizConstants.VK_STATUS_SUSPENDING);
      vk.setCreatedAt(now);
      vk.setExpiresAt(now.plusMonths(BizConstants.VIRTUAL_KEY_VALID_MONTHS));
      virtualKeyMapper.insert(vk);
    }
    String gatewayId = blankToNull(vk.getGatewayId());
    boolean keyGone = false;
    if (gatewayId == null) {
      GatewayService.GatewayVirtualKey existing =
          gatewayEntityService.findGatewayVirtualKeyByName(vk.getName());
      if (existing != null) {
        gatewayId = existing.id();
        persistGatewayId(memberId, gatewayId);
      } else {
        keyGone = true;
      }
    }
    if (!keyGone && gatewayId != null) {
      try {
        gatewayService.updateVirtualKey(gatewayId, null, null, false);
      } catch (GatewayNotFoundException e) {
        keyGone = true;
      }
      if (!keyGone) {
        // 第③步失败时接口返回失败，成员停在「停用中」，由对账任务重试删除
        gatewayService.deleteVirtualKey(gatewayId);
      }
    }
    MemberDO fresh = memberMapper.selectById(memberId);
    int freshVersion = fresh.getVersion() == null ? 1 : fresh.getVersion();
    transactionTemplate.executeWithoutResult(
        status -> {
          int updated =
              memberMapper.update(
                  null,
                  new UpdateWrapper<MemberDO>()
                      .eq("id", memberId)
                      .eq("version", freshVersion)
                      .set("status", BizConstants.MEMBER_STATUS_DISABLED)
                      .set("version", freshVersion + 1));
          if (updated == 0) {
            throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
          }
          virtualKeyMapper.update(
              null,
              new UpdateWrapper<VirtualKeyDO>()
                  .eq("member_id", memberId)
                  .set("status", BizConstants.VK_STATUS_DISABLED)
                  .set("gateway_id", null));
        });
    MemberRow row = memberMapper.selectRow(tenantId, memberId);
    return toMemberVO(row, null, row.getVersion(), null);
  }

  @Override
  public MemberVO activateMember(String tenantId, String memberId, String idempotencyKey) {
    MemberDO acting = guard.requireConsoleAdmin(tenantId);
    return idempotencyService.execute(
        "member-activate:" + tenantId + ":" + acting.getId() + ":" + memberId,
        idempotencyKey,
        () -> doActivate(tenantId, memberId));
  }

  private MemberVO doActivate(String tenantId, String memberId) {
    TenantDO tenant = guard.requireTenant(tenantId);
    guard.requireTenantActive(tenant);
    MemberDO member = requireMember(tenantId, memberId);
    if (BizConstants.MEMBER_STATUS_ACTIVE.equals(member.getStatus())) {
      throw new BusinessException(
          ErrorCodes.TARGET_STATUS_INVALID,
          422,
          "目标状态不合法",
          Map.of("reason", "成员已是正常"));
    }
    VirtualKeyDO vk = virtualKeyMapper.selectById(memberId);
    String name =
        vk != null && vk.getName() != null && !vk.getName().isBlank()
            ? vk.getName()
            : virtualKeyName(tenantId, memberId);
    OffsetDateTime now = DateTimes.now();
    OffsetDateTime expires = now.plusMonths(BizConstants.VIRTUAL_KEY_VALID_MONTHS);

    GatewayService.GatewayVirtualKey leftover =
        gatewayEntityService.findGatewayVirtualKeyByName(name);
    if (leftover != null) {
      gatewayService.deleteVirtualKey(leftover.id());
    }
    String teamId = null;
    String customerId = null;
    DepartmentDO dept = resolveMemberDepartment(member);
    if (dept != null) {
      teamId = gatewayEntityService.ensureTeamId(dept);
    } else {
      customerId = gatewayEntityService.ensureCustomerId(tenant);
    }
    GatewayService.GatewayVirtualKey created =
        gatewayService.createVirtualKey(name, teamId, customerId, expires);
    providerAccessSyncService.applyToVirtualKey(tenantId, created.id());
    int oldVersion = member.getVersion() == null ? 1 : member.getVersion();
    try {
      transactionTemplate.executeWithoutResult(
          status -> {
            int updated =
                memberMapper.update(
                    null,
                    new UpdateWrapper<MemberDO>()
                        .eq("id", memberId)
                        .eq("version", oldVersion)
                        .set("status", BizConstants.MEMBER_STATUS_ACTIVE)
                        .set("version", oldVersion + 1));
            if (updated == 0) {
              throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
            }
            if (vk == null) {
              VirtualKeyDO row = new VirtualKeyDO();
              row.setMemberId(memberId);
              row.setTenantId(tenantId);
              row.setName(name);
              row.setStatus(BizConstants.VK_STATUS_ACTIVE);
              row.setGatewayId(created.id());
              row.setCreatedAt(now);
              row.setExpiresAt(expires);
              row.setRotatedAt(now);
              virtualKeyMapper.insert(row);
            } else {
              virtualKeyMapper.update(
                  null,
                  new UpdateWrapper<VirtualKeyDO>()
                      .eq("member_id", memberId)
                      .set("name", name)
                      .set("status", BizConstants.VK_STATUS_ACTIVE)
                      .set("gateway_id", created.id())
                      .set("created_at", now)
                      .set("expires_at", expires)
                      .set("rotated_at", now));
            }
          });
    } catch (RuntimeException e) {
      cleanupGatewayKey(created.id());
      throw e;
    }
    MemberRow row = memberMapper.selectRow(tenantId, memberId);
    return toMemberVO(row, null, row.getVersion(), null);
  }

  @Override
  public MemberVO rotateKey(String tenantId, String memberId, String idempotencyKey) {
    MemberDO acting = guard.requireConsoleAdmin(tenantId);
    return idempotencyService.execute(
        "member-rotate:" + tenantId + ":" + acting.getId() + ":" + memberId,
        idempotencyKey,
        () -> doRotate(tenantId, memberId));
  }

  private MemberVO doRotate(String tenantId, String memberId) {
    MemberDO member = requireMember(tenantId, memberId);
    if (!BizConstants.MEMBER_STATUS_ACTIVE.equals(member.getStatus())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "成员状态不允许此操作");
    }
    VirtualKeyDO vk = virtualKeyMapper.selectById(memberId);
    if (vk == null || !BizConstants.VK_STATUS_ACTIVE.equals(vk.getStatus())) {
      throw new BusinessException(
          ErrorCodes.TARGET_STATUS_INVALID, 422, "虚拟 Key 已停用，没有可轮换的 Key");
    }
    String gatewayId = blankToNull(vk.getGatewayId());
    GatewayService.GatewayVirtualKey rotated = null;
    if (gatewayId != null) {
      try {
        rotated = gatewayService.rotateVirtualKey(gatewayId);
      } catch (GatewayNotFoundException e) {
        gatewayId = null;
        rotated = null;
      }
    }
    if (rotated == null) {
      GatewayService.GatewayVirtualKey existing =
          gatewayEntityService.findGatewayVirtualKeyByName(vk.getName());
      if (existing != null) {
        gatewayId = existing.id();
        rotated = gatewayService.rotateVirtualKey(gatewayId);
      }
    }
    OffsetDateTime rotatedAt = null;
    if (rotated == null) {
      // 网关侧没有这把 Key：按当前部门重建一把，等同轮换出全新值
      String teamId = null;
      String customerId = null;
      DepartmentDO dept = resolveMemberDepartment(member);
      if (dept != null) {
        teamId = gatewayEntityService.ensureTeamId(dept);
      } else {
        customerId = gatewayEntityService.ensureCustomerId(guard.requireTenant(tenantId));
      }
      OffsetDateTime expires =
          vk.getExpiresAt() != null
              ? vk.getExpiresAt()
              : DateTimes.now().plusMonths(BizConstants.VIRTUAL_KEY_VALID_MONTHS);
      rotated = gatewayService.createVirtualKey(vk.getName(), teamId, customerId, expires);
      gatewayId = rotated.id();
      providerAccessSyncService.applyToVirtualKey(tenantId, gatewayId);
      rotatedAt = DateTimes.now();
    } else {
      rotatedAt = DateTimes.parseOffsetDateTime(rotated.rotatedAt());
      if (rotatedAt == null) {
        rotatedAt = DateTimes.now();
      }
    }
    if (gatewayId != null) {
      providerAccessSyncService.applyToVirtualKey(tenantId, gatewayId);
    }
    final String finalGatewayId = gatewayId;
    final OffsetDateTime finalRotatedAt = rotatedAt;
    final String newValue = rotated.value();
    try {
      transactionTemplate.executeWithoutResult(
          status -> {
            int updated =
                virtualKeyMapper.update(
                    null,
                    new UpdateWrapper<VirtualKeyDO>()
                        .eq("member_id", memberId)
                        .set("rotated_at", finalRotatedAt)
                        .set("gateway_id", finalGatewayId)
                        .set("status", BizConstants.VK_STATUS_ACTIVE));
            if (updated == 0) {
              throw new IllegalStateException("virtual key row missing");
            }
          });
    } catch (RuntimeException e) {
      log.error("virtual key rotated at gateway but local update failed: member={}", memberId, e);
      throw new BusinessException(
          ErrorCodes.GATEWAY_MISMATCH, 502, "网关返回结果与本地校验不一致（需补偿）");
    }
    MemberRow row = memberMapper.selectRow(tenantId, memberId);
    return toMemberVO(row, newValue, row.getVersion(), null);
  }

  @Override
  public MemberVO changeDepartment(
      String tenantId, String memberId, MemberDepartmentRequest request, String idempotencyKey) {
    MemberDO acting = guard.requireConsoleAdmin(tenantId);
    return idempotencyService.execute(
        "member-department:" + tenantId + ":" + acting.getId() + ":" + memberId,
        idempotencyKey,
        () -> doChangeDepartment(tenantId, memberId, request));
  }

  private MemberVO doChangeDepartment(
      String tenantId, String memberId, MemberDepartmentRequest request) {
    TenantDO tenant = guard.requireTenant(tenantId);
    guard.requireTenantActive(tenant);
    MemberDO member = requireMember(tenantId, memberId);
    if (!BizConstants.MEMBER_STATUS_ACTIVE.equals(member.getStatus())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "成员状态不允许此操作");
    }
    if (request.getVersion() != null
        && member.getVersion() != null
        && !request.getVersion().equals(member.getVersion())) {
      throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
    }
    DepartmentDO targetDept = departmentMapper.selectById(request.getDeptId().trim());
    if (targetDept == null || !tenantId.equals(targetDept.getTenantId())) {
      throw new BusinessException(ErrorCodes.TENANT_MISMATCH, 404, "成员或目标部门不属于本企业");
    }
    VirtualKeyDO vk = virtualKeyMapper.selectById(memberId);
    String gatewayKeyId = null;
    if (vk != null) {
      gatewayKeyId = blankToNull(vk.getGatewayId());
      if (gatewayKeyId == null) {
        GatewayService.GatewayVirtualKey existing =
            gatewayEntityService.findGatewayVirtualKeyByName(vk.getName());
        if (existing != null) {
          gatewayKeyId = existing.id();
          persistGatewayId(memberId, gatewayKeyId);
        }
      }
    }
    String newTeamId = gatewayEntityService.ensureTeamId(targetDept);
    String oldTeamId = null;
    String oldCustomerId = null;
    DepartmentDO oldDept = resolveMemberDepartment(member);
    if (oldDept != null) {
      oldTeamId = gatewayEntityService.ensureTeamId(oldDept);
    } else {
      oldCustomerId = gatewayEntityService.ensureCustomerId(tenant);
    }
    boolean createdNew = false;
    String createdKeyId = null;
    if (vk != null) {
      if (gatewayKeyId != null) {
        gatewayService.updateVirtualKey(gatewayKeyId, newTeamId, null, null);
        providerAccessSyncService.applyToVirtualKey(tenantId, gatewayKeyId);
      } else {
        OffsetDateTime expires =
            vk.getExpiresAt() != null
                ? vk.getExpiresAt()
                : DateTimes.now().plusMonths(BizConstants.VIRTUAL_KEY_VALID_MONTHS);
        GatewayService.GatewayVirtualKey created =
            gatewayService.createVirtualKey(vk.getName(), newTeamId, null, expires);
        gatewayKeyId = created.id();
        createdKeyId = created.id();
        createdNew = true;
        providerAccessSyncService.applyToVirtualKey(tenantId, gatewayKeyId);
      }
    }
    final String finalGatewayKeyId = gatewayKeyId;
    final boolean finalCreatedNew = createdNew;
    final String finalCreatedKeyId = createdKeyId;
    int oldVersion = member.getVersion() == null ? 1 : member.getVersion();
    try {
      transactionTemplate.executeWithoutResult(
          status -> {
            int updated =
                memberMapper.update(
                    null,
                    new UpdateWrapper<MemberDO>()
                        .eq("id", memberId)
                        .eq("version", oldVersion)
                        .set("dept_id", targetDept.getId())
                        .set("version", oldVersion + 1));
            if (updated == 0) {
              throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
            }
            if (finalCreatedNew) {
              virtualKeyMapper.update(
                  null,
                  new UpdateWrapper<VirtualKeyDO>()
                      .eq("member_id", memberId)
                      .set("gateway_id", finalCreatedKeyId));
            }
          });
    } catch (RuntimeException e) {
      // 本地事务失败：把网关的 Team 归属改回旧值，改不回的交由对账任务覆盖
      try {
        if (finalCreatedNew) {
          gatewayService.deleteVirtualKey(finalCreatedKeyId);
        } else if (finalGatewayKeyId != null) {
          gatewayService.updateVirtualKey(
              finalGatewayKeyId, oldTeamId, oldTeamId == null ? oldCustomerId : null, null);
        }
      } catch (RuntimeException rollbackError) {
        log.warn("gateway rollback after department change failed: member={}", memberId);
      }
      throw e;
    }
    MemberRow row = memberMapper.selectRow(tenantId, memberId);
    return toMemberVO(row, null, row.getVersion(), null);
  }

  @Override
  public ImportResultVO importMembers(String tenantId, MultipartFile file, String idempotencyKey) {
    MemberDO acting = guard.requireConsoleAdmin(tenantId);
    return idempotencyService.execute(
        "member-import:" + tenantId + ":" + acting.getId(),
        idempotencyKey,
        () -> doImport(tenantId, file));
  }

  private ImportResultVO doImport(String tenantId, MultipartFile file) {
    TenantDO tenant = guard.requireTenant(tenantId);
    guard.requireTenantActive(tenant);
    List<TabularImportParser.Row> rows = TabularImportParser.parse(file);
    if (!rows.isEmpty()) {
      // 先确认网关可用：网关离线时整批按 50301 / 50201 失败，不做半批
      gatewayEntityService.ensureCustomerId(tenant);
    }
    int added = 0;
    List<ImportItemVO> items = new ArrayList<>();
    List<ImportFailedItemVO> failedItems = new ArrayList<>();
    for (TabularImportParser.Row row : rows) {
      try {
        String email = trimToNull(row.email());
        if (email != null && !EMAIL_PATTERN.matcher(email).matches()) {
          throw fieldError("email", "邮箱格式不正确");
        }
        String deptId = null;
        String deptName = trimToNull(row.department());
        if (deptName != null) {
          DepartmentDO dept = findDepartmentByName(tenantId, deptName);
          if (dept == null) {
            throw new BusinessException(
                ErrorCodes.VALIDATION_FAILED,
                422,
                "业务校验不通过",
                Map.of("reason", "部门「" + deptName + "」在本企业不存在"));
          }
          deptId = dept.getId();
        }
        MemberVO vo =
            provisionMember(
                tenant,
                row.name(),
                row.account(),
                email,
                deptId,
                BizConstants.SOURCE_IMPORT);
        items.add(
            new ImportItemVO(
                row.rowNumber(), vo.id(), vo.name(), vo.account(), vo.deptId(), vo.status()));
        added++;
      } catch (BusinessException e) {
        failedItems.add(
            new ImportFailedItemVO(
                row.rowNumber(),
                row.name() == null ? "" : row.name(),
                row.account() == null ? "" : row.account(),
                e.getCode(),
                e.getMessage()));
      } catch (RuntimeException e) {
        log.error("import row failed unexpectedly: row={}", row.rowNumber(), e);
        failedItems.add(
            new ImportFailedItemVO(
                row.rowNumber(),
                row.name() == null ? "" : row.name(),
                row.account() == null ? "" : row.account(),
                ErrorCodes.INTERNAL,
                "服务内部错误"));
      }
    }
    writeSyncLog(
        tenantId,
        BizConstants.SYNC_SOURCE_MANUAL,
        added,
        0,
        0,
        failedItems.isEmpty()
            ? BizConstants.SYNC_RESULT_SUCCESS
            : BizConstants.SYNC_RESULT_PARTIAL,
        "管理员手动批量导入");
    return new ImportResultVO(rows.size(), added, 0, failedItems.size(), items, failedItems);
  }

  @Override
  public AdminListVO listAdmins(String tenantId, Integer pageParam, Integer pageSizeParam) {
    guard.requireConsoleAdmin(tenantId);
    int page = pageOf(pageParam, "page");
    int pageSize = pageSizeOf(pageSizeParam, BizConstants.MEMBER_PAGE_SIZE, "pageSize");
    MemberRow ownerRow = memberMapper.selectOwnerRow(tenantId);
    AdminOwnerVO owner =
        ownerRow == null
            ? null
            : new AdminOwnerVO(
                ownerRow.getId(),
                ownerRow.getName(),
                ownerRow.getAccount(),
                ownerRow.getEmail(),
                ownerRow.getDeptId(),
                ownerRow.getDeptName(),
                ownerRow.getStatus(),
                DateTimes.formatDateTime(ownerRow.getLastLoginAt()));
    List<MemberRow> deputyRows =
        memberMapper.listDeputyRows(tenantId, pageSize, (page - 1) * pageSize);
    List<DeputyVO> deputies = new ArrayList<>();
    for (MemberRow row : deputyRows) {
      deputies.add(
          new DeputyVO(
              row.getId(),
              row.getName(),
              row.getAccount(),
              row.getEmail(),
              row.getDeptId(),
              row.getDeptName(),
              row.getStatus(),
              DateTimes.formatDateTime(row.getLastLoginAt()),
              DateTimes.formatDateTime(row.getAppointedAt())));
    }
    long deputyTotal = memberMapper.countDeputies(tenantId);
    long memberCount = memberMapper.countMembers(tenantId);
    long appointableCount =
        memberMapper.countByRoleStatus(
            tenantId, BizConstants.ROLE_MEMBER, BizConstants.MEMBER_STATUS_ACTIVE);
    return new AdminListVO(
        owner,
        new DeputyListVO(deputies, new PageVO(page, pageSize, deputyTotal)),
        memberCount,
        appointableCount);
  }

  @Override
  public MemberVO appointAdmin(String tenantId, AdminAppointRequest request, String idempotencyKey) {
    MemberDO acting = guard.requireOwner(tenantId);
    return idempotencyService.execute(
        "admin-appoint:" + tenantId + ":" + acting.getId(),
        idempotencyKey,
        () -> {
          MemberDO target = requireMember(tenantId, request.getMemberId().trim());
          if (!BizConstants.ROLE_MEMBER.equals(target.getRole())) {
            throw new BusinessException(
                ErrorCodes.VALIDATION_FAILED,
                422,
                "业务校验不通过",
                Map.of("reason", "只能任命状态正常的普通成员，该成员已是副管理员或主管理员"));
          }
          if (!BizConstants.MEMBER_STATUS_ACTIVE.equals(target.getStatus())) {
            throw new BusinessException(
                ErrorCodes.VALIDATION_FAILED,
                422,
                "业务校验不通过",
                Map.of("reason", "只能任命状态正常的普通成员，该成员状态不是正常"));
          }
          OffsetDateTime now = DateTimes.now();
          int oldVersion = target.getVersion() == null ? 1 : target.getVersion();
          transactionTemplate.executeWithoutResult(
              status -> {
                int updated =
                    memberMapper.update(
                        null,
                        new UpdateWrapper<MemberDO>()
                            .eq("id", target.getId())
                            .eq("version", oldVersion)
                            .set("role", BizConstants.ROLE_DEPUTY)
                            .set("appointed_at", now)
                            .set("version", oldVersion + 1));
                if (updated == 0) {
                  throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
                }
              });
          MemberRow row = memberMapper.selectRow(tenantId, target.getId());
          return toMemberVO(row, null, row.getVersion(), null);
        });
  }

  @Override
  public void revokeAdmin(String tenantId, String memberId) {
    guard.requireOwner(tenantId);
    MemberDO target = requireMember(tenantId, memberId);
    if (!BizConstants.ROLE_DEPUTY.equals(target.getRole())) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "成员不存在或不是副管理员");
    }
    if (!BizConstants.MEMBER_STATUS_ACTIVE.equals(target.getStatus())) {
      throw new BusinessException(
          ErrorCodes.TARGET_STATUS_INVALID, 422, "成员状态不是正常，不能撤销");
    }
    int oldVersion = target.getVersion() == null ? 1 : target.getVersion();
    transactionTemplate.executeWithoutResult(
        status -> {
          int updated =
              memberMapper.update(
                  null,
                  new UpdateWrapper<MemberDO>()
                      .eq("id", memberId)
                      .eq("version", oldVersion)
                      .set("role", BizConstants.ROLE_MEMBER)
                      .set("appointed_at", null)
                      .set("version", oldVersion + 1));
          if (updated == 0) {
            throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
          }
        });
  }

  /** 注册成员：本地校验 → Bifrost 建虚拟 Key → 本地事务写入（失败删网关刚建的）。 */
  private MemberVO provisionMember(
      TenantDO tenant,
      String name,
      String account,
      String email,
      String deptId,
      String source) {
    String tenantId = tenant.getId();
    String trimmedName = name == null ? "" : name.trim();
    if (trimmedName.isEmpty()) {
      throw fieldError("name", "姓名不能为空");
    }
    String trimmedAccount = account == null ? "" : account.trim();
    if (!Pattern.matches(BizConstants.ACCOUNT_PATTERN, trimmedAccount)) {
      throw fieldError("account", "账号要以字母开头，只能包含字母、数字、点、下划线、短横线");
    }
    if (memberMapper.selectByAccount(trimmedAccount) != null) {
      throw new BusinessException(
          ErrorCodes.CONFLICT, 409, "账号已被占用", Map.of("field", "account"));
    }
    DepartmentDO dept = null;
    if (deptId != null) {
      dept = departmentMapper.selectById(deptId);
      if (dept == null || !tenantId.equals(dept.getTenantId())) {
        throw new BusinessException(ErrorCodes.TENANT_MISMATCH, 404, "部门不属于本企业");
      }
    }
    String memberId = generateId(BizConstants.MEMBER_ID_PREFIX);
    for (int i = 0; i < 5 && memberMapper.selectById(memberId) != null; i++) {
      memberId = generateId(BizConstants.MEMBER_ID_PREFIX);
    }
    String vkName = virtualKeyName(tenantId, memberId);
    OffsetDateTime now = DateTimes.now();
    OffsetDateTime expires = now.plusMonths(BizConstants.VIRTUAL_KEY_VALID_MONTHS);
    String teamId = null;
    String customerId = null;
    if (dept != null) {
      teamId = gatewayEntityService.ensureTeamId(dept);
    } else {
      customerId = gatewayEntityService.ensureCustomerId(tenant);
    }
    GatewayService.GatewayVirtualKey created =
        gatewayService.createVirtualKey(vkName, teamId, customerId, expires);
    providerAccessSyncService.applyToVirtualKey(tenantId, created.id());
    final String finalMemberId = memberId;
    try {
      transactionTemplate.executeWithoutResult(
          status -> {
            MemberDO member = new MemberDO();
            member.setId(finalMemberId);
            member.setTenantId(tenantId);
            member.setName(trimmedName);
            member.setAccount(trimmedAccount);
            member.setEmail(email);
            member.setPhone("");
            member.setDeptId(deptId);
            member.setPasswordHash(passwordEncoder.encode(BizConstants.DEFAULT_MEMBER_PASSWORD));
            member.setRole(BizConstants.ROLE_MEMBER);
            member.setStatus(BizConstants.MEMBER_STATUS_ACTIVE);
            member.setSource(source == null ? BizConstants.SOURCE_MANUAL : source);
            member.setVersion(1);
            member.setCreatedAt(now);
            memberMapper.insert(member);
            VirtualKeyDO vk = new VirtualKeyDO();
            vk.setMemberId(finalMemberId);
            vk.setTenantId(tenantId);
            vk.setName(vkName);
            vk.setStatus(BizConstants.VK_STATUS_ACTIVE);
            vk.setGatewayId(created.id());
            vk.setCreatedAt(now);
            vk.setExpiresAt(expires);
            virtualKeyMapper.insert(vk);
          });
    } catch (DuplicateKeyException e) {
      cleanupGatewayKey(created.id());
      throw new BusinessException(
          ErrorCodes.CONFLICT, 409, "账号已被占用", Map.of("field", "account"));
    } catch (RuntimeException e) {
      cleanupGatewayKey(created.id());
      throw e;
    }
    MemberRow row = memberMapper.selectRow(tenantId, finalMemberId);
    return toMemberVO(row, created.value(), 1, null);
  }

  private MemberUsageVO buildUsage(MemberDO member, MemberRow row) {
    LocalDate to = DateTimes.today();
    LocalDate from = to.minusDays(BizConstants.USAGE_DAYS - 1L);
    Map<LocalDate, long[]> dayStats = new HashMap<>();
    Map<String, long[]> modelStats = new LinkedHashMap<>();
    long totalCalls = 0;
    long totalTokens = 0;
    boolean activeMember = BizConstants.MEMBER_STATUS_ACTIVE.equals(member.getStatus());
    boolean activeKey =
        row.getVkStatus() != null && BizConstants.VK_STATUS_ACTIVE.equals(row.getVkStatus());
    if (activeMember && activeKey && row.getVkName() != null) {
      String gatewayId = blankToNull(row.getVkGatewayId());
      if (gatewayId == null) {
        GatewayService.GatewayVirtualKey existing =
            gatewayEntityService.findGatewayVirtualKeyByName(row.getVkName());
        gatewayId = existing == null ? null : existing.id();
      }
      if (gatewayId != null) {
        List<GatewayService.GatewayLogRow> logs =
            gatewayService.listLogs(gatewayId, DateTimes.startOfDay(from), DateTimes.startOfDay(to.plusDays(1)));
        for (GatewayService.GatewayLogRow log : logs) {
          OffsetDateTime ts = DateTimes.parseOffsetDateTime(log.timestamp());
          if (ts == null) {
            continue;
          }
          LocalDate date = DateTimes.toLocalDate(ts);
          if (date.isBefore(from) || date.isAfter(to)) {
            continue;
          }
          long[] day = dayStats.computeIfAbsent(date, k -> new long[] {0, 0});
          day[0] += 1;
          day[1] += log.tokens();
          String model = log.model() == null || log.model().isBlank() ? "未知模型" : log.model();
          long[] modelStat = modelStats.computeIfAbsent(model, k -> new long[] {0, 0});
          modelStat[0] += 1;
          modelStat[1] += log.tokens();
          totalCalls += 1;
          totalTokens += log.tokens();
        }
      }
    }
    List<UsageDayVO> series = new ArrayList<>();
    for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
      long[] stat = dayStats.getOrDefault(d, new long[] {0, 0});
      series.add(new UsageDayVO(DateTimes.formatDate(d), stat[0], stat[1]));
    }
    List<UsageModelVO> byModel = new ArrayList<>();
    for (Map.Entry<String, long[]> e : modelStats.entrySet()) {
      byModel.add(new UsageModelVO(e.getKey(), e.getKey(), e.getValue()[0], e.getValue()[1]));
    }
    byModel.sort(Comparator.comparingLong(UsageModelVO::tokens).reversed());
    long dailyAvg = Math.round(totalCalls / (double) BizConstants.USAGE_DAYS);
    return new MemberUsageVO(
        DateTimes.formatDate(from),
        DateTimes.formatDate(to),
        totalCalls,
        totalTokens,
        dailyAvg,
        series,
        byModel);
  }

  private MemberVO toMemberVO(
      MemberRow row, String vkValue, Integer version, MemberUsageVO usage) {
    VirtualKeyVO virtualKey = null;
    if (row.getVkName() != null) {
      virtualKey =
          new VirtualKeyVO(
              row.getVkName(),
              row.getVkStatus(),
              vkValue,
              DateTimes.formatDate(row.getVkCreatedAt()),
              DateTimes.formatDate(row.getVkExpiresAt()),
              DateTimes.formatDateTime(row.getVkRotatedAt()));
    }
    return new MemberVO(
        row.getId(),
        row.getName(),
        row.getAccount(),
        row.getEmail(),
        row.getPhone(),
        row.getDeptId(),
        row.getDeptName(),
        row.getRole(),
        row.getStatus(),
        row.getSource(),
        virtualKey,
        DateTimes.formatDateTime(row.getLastLoginAt()),
        DateTimes.formatDate(row.getCreatedAt()),
        version,
        usage);
  }

  private MemberDO requireMember(String tenantId, String memberId) {
    MemberDO member = memberMapper.selectById(memberId);
    if (member == null) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "成员不存在");
    }
    if (!tenantId.equals(member.getTenantId())) {
      throw new BusinessException(ErrorCodes.TENANT_MISMATCH, 404, "成员不属于本企业");
    }
    return member;
  }

  private DepartmentDO resolveMemberDepartment(MemberDO member) {
    String deptId = blankToNull(member.getDeptId());
    if (deptId == null) {
      return null;
    }
    DepartmentDO dept = departmentMapper.selectById(deptId);
    if (dept == null || !member.getTenantId().equals(dept.getTenantId())) {
      return null;
    }
    return dept;
  }

  private DepartmentDO findDepartmentByName(String tenantId, String name) {
    List<DepartmentDO> list =
        departmentMapper.selectList(
            new QueryWrapper<DepartmentDO>().eq("tenant_id", tenantId).eq("name", name).last("limit 1"));
    return list.isEmpty() ? null : list.get(0);
  }

  private void writeSyncLog(
      String tenantId,
      String source,
      int added,
      int updated,
      int disabled,
      String result,
      String message) {
    SyncLogDO syncLog = new SyncLogDO();
    syncLog.setId(generateId(BizConstants.SYNC_LOG_ID_PREFIX));
    syncLog.setTenantId(tenantId);
    syncLog.setSource(source);
    syncLog.setSyncedAt(DateTimes.now());
    syncLog.setResult(result);
    syncLog.setAdded(added);
    syncLog.setUpdated(updated);
    syncLog.setDisabled(disabled);
    syncLog.setMessage(message);
    syncLogMapper.insert(syncLog);
  }

  private void revokeTokens(String memberId) {
    try {
      StpUtil.logout(memberId);
    } catch (RuntimeException e) {
      log.warn("revoke login tokens failed: member={}", memberId);
    }
  }

  private void persistGatewayId(String memberId, String gatewayId) {
    virtualKeyMapper.update(
        null,
        new UpdateWrapper<VirtualKeyDO>()
            .eq("member_id", memberId)
            .set("gateway_id", gatewayId));
  }

  private void cleanupGatewayKey(String gatewayId) {
    try {
      gatewayService.deleteVirtualKey(gatewayId);
    } catch (RuntimeException e) {
      log.warn("gateway virtual key cleanup failed: {}", gatewayId);
    }
  }

  private static String virtualKeyName(String tenantId, String memberId) {
    return BizConstants.VIRTUAL_KEY_PREFIX
        + tenantId.replace("-", "")
        + "-"
        + memberId.replace("-", "");
  }

  private static String generateId(String prefix) {
    return prefix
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

  private static String blankToNull(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    return value;
  }
}
