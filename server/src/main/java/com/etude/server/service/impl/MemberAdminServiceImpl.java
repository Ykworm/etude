package com.etude.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.DateTimes;
import com.etude.server.common.ErrorCodes;
import com.etude.server.common.IdGenerator;
import com.etude.server.common.Params;
import com.etude.server.dto.AdminAppointRequest;
import com.etude.server.dto.MemberCreateRequest;
import com.etude.server.dto.MemberDepartmentRequest;
import com.etude.server.dto.MemberListQuery;
import com.etude.server.entity.DepartmentDO;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.MemberRow;
import com.etude.server.entity.TenantDO;
import com.etude.server.entity.VirtualKeyDO;
import com.etude.server.mapper.DepartmentMapper;
import com.etude.server.mapper.MemberMapper;
import com.etude.server.mapper.VirtualKeyMapper;
import com.etude.server.service.GatewayEntityService;
import com.etude.server.service.GatewayNotFoundException;
import com.etude.server.service.GatewayService;
import com.etude.server.service.IdempotencyService;
import com.etude.server.service.MemberAdminService;
import com.etude.server.service.ProviderAccessSyncService;
import com.etude.server.service.TenantGuardService;
import com.etude.server.service.impl.member.MemberImportHandler;
import com.etude.server.service.impl.member.MemberQueryHandler;
import com.etude.server.service.impl.member.MemberSupport;
import com.etude.server.service.impl.member.TenantAdminHandler;
import com.etude.server.vo.AdminListVO;
import com.etude.server.vo.ImportResultVO;
import com.etude.server.vo.MemberListVO;
import com.etude.server.vo.MemberProjectListVO;
import com.etude.server.vo.MemberVO;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/** 成员生命周期与控制台管理门面服务。 */
@Service
public class MemberAdminServiceImpl implements MemberAdminService {

  private static final Logger log = LoggerFactory.getLogger(MemberAdminServiceImpl.class);

  private final TenantGuardService guard;
  private final MemberMapper memberMapper;
  private final DepartmentMapper departmentMapper;
  private final VirtualKeyMapper virtualKeyMapper;
  private final GatewayService gatewayService;
  private final GatewayEntityService gatewayEntityService;
  private final PasswordEncoder passwordEncoder;
  private final TransactionTemplate transactionTemplate;
  private final IdempotencyService idempotencyService;
  private final ProviderAccessSyncService providerAccessSyncService;
  private final MemberSupport support;
  private final MemberQueryHandler queryHandler;
  private final MemberImportHandler importHandler;
  private final TenantAdminHandler adminHandler;

  public MemberAdminServiceImpl(
      TenantGuardService guard,
      MemberMapper memberMapper,
      DepartmentMapper departmentMapper,
      VirtualKeyMapper virtualKeyMapper,
      GatewayService gatewayService,
      GatewayEntityService gatewayEntityService,
      PasswordEncoder passwordEncoder,
      TransactionTemplate transactionTemplate,
      IdempotencyService idempotencyService,
      ProviderAccessSyncService providerAccessSyncService,
      MemberSupport support,
      MemberQueryHandler queryHandler,
      MemberImportHandler importHandler,
      TenantAdminHandler adminHandler) {
    this.guard = guard;
    this.memberMapper = memberMapper;
    this.departmentMapper = departmentMapper;
    this.virtualKeyMapper = virtualKeyMapper;
    this.gatewayService = gatewayService;
    this.gatewayEntityService = gatewayEntityService;
    this.passwordEncoder = passwordEncoder;
    this.transactionTemplate = transactionTemplate;
    this.idempotencyService = idempotencyService;
    this.providerAccessSyncService = providerAccessSyncService;
    this.support = support;
    this.queryHandler = queryHandler;
    this.importHandler = importHandler;
    this.adminHandler = adminHandler;
  }

  /** 按条件分页查询企业成员列表。 */
  @Override
  public MemberListVO listMembers(String tenantId, MemberListQuery query) {
    return queryHandler.listMembers(tenantId, query);
  }

  /** 查询成员详情及近 30 天网关调用统计。 */
  @Override
  public MemberVO getMember(String tenantId, String memberId) {
    return queryHandler.getMember(tenantId, memberId);
  }

  /** 查询成员参加的本企业项目列表。 */
  @Override
  public MemberProjectListVO listMemberProjects(String tenantId, String memberId) {
    return queryHandler.listMemberProjects(tenantId, memberId);
  }

  /** 幂等创建单个成员。 */
  @Override
  public MemberVO createMember(String tenantId, MemberCreateRequest request, String idempotencyKey) {
    MemberDO acting = guard.requireConsoleAdmin(tenantId);
    return idempotencyService.execute(
        "member-create:" + tenantId + ":" + acting.getId(),
        idempotencyKey,
        () -> {
          TenantDO tenant = guard.requireTenant(tenantId);
          guard.requireTenantActive(tenant);
          String email = Params.trimToNull(request.getEmail());
          if (email != null && !MemberSupport.EMAIL_PATTERN.matcher(email).matches()) {
            throw Params.badRequest("email", "邮箱格式不正确");
          }
          return provisionMember(
              tenant,
              request.getName().trim(),
              request.getAccount().trim(),
              email,
              Params.trimToNull(request.getDeptId()),
              BizConstants.SOURCE_MANUAL);
        });
  }

  /** 幂等停用成员。 */
  @Override
  public MemberVO deactivateMember(String tenantId, String memberId, String idempotencyKey) {
    MemberDO acting = guard.requireConsoleAdmin(tenantId);
    return idempotencyService.execute(
        "member-deactivate:" + tenantId + ":" + acting.getId() + ":" + memberId,
        idempotencyKey,
        () -> doDeactivate(tenantId, acting, memberId));
  }

  /** 停用成员核心顺序：权限校验 → 本地置停用中并踢登录态 → 网关置停用并删 Key → 本地置已停用。 */
  private MemberVO doDeactivate(String tenantId, MemberDO acting, String memberId) {
    TenantDO tenant = guard.requireTenant(tenantId);
    guard.requireTenantActive(tenant);
    MemberDO member = support.requireMember(tenantId, memberId);
    if (BizConstants.ROLE_OWNER.equals(member.getRole())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "主管理员不可停用");
    }
    if (BizConstants.ROLE_DEPUTY.equals(acting.getRole())
        && BizConstants.ROLE_DEPUTY.equals(member.getRole())
        && !acting.getId().equals(member.getId())) {
      throw new BusinessException(ErrorCodes.ROLE_DENIED, 403, "副管理员不能停用其他副管理员");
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
              created.setName(support.virtualKeyName(tenantId, memberId));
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
    support.revokeTokens(memberId);

    VirtualKeyDO vk = virtualKeyMapper.selectById(memberId);
    if (vk == null) {
      OffsetDateTime now = DateTimes.now();
      vk = new VirtualKeyDO();
      vk.setMemberId(memberId);
      vk.setTenantId(tenantId);
      vk.setName(support.virtualKeyName(tenantId, memberId));
      vk.setStatus(BizConstants.VK_STATUS_SUSPENDING);
      vk.setCreatedAt(now);
      vk.setExpiresAt(now.plusMonths(BizConstants.VIRTUAL_KEY_VALID_MONTHS));
      virtualKeyMapper.insert(vk);
    }
    String gatewayId = Params.blankToNull(vk.getGatewayId());
    boolean keyGone = false;
    if (gatewayId == null) {
      GatewayService.GatewayVirtualKey existing =
          gatewayEntityService.findGatewayVirtualKeyByName(vk.getName());
      if (existing != null) {
        gatewayId = existing.id();
        support.persistGatewayId(memberId, gatewayId);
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
    return support.toMemberVO(row, null, row.getVersion(), null);
  }

  /** 幂等启用成员。 */
  @Override
  public MemberVO activateMember(String tenantId, String memberId, String idempotencyKey) {
    MemberDO acting = guard.requireConsoleAdmin(tenantId);
    return idempotencyService.execute(
        "member-activate:" + tenantId + ":" + acting.getId() + ":" + memberId,
        idempotencyKey,
        () -> doActivate(tenantId, memberId));
  }

  /** 启用成员核心顺序：清理残留 Key → 网关重建虚拟 Key → 本地恢复正常。 */
  private MemberVO doActivate(String tenantId, String memberId) {
    TenantDO tenant = guard.requireTenant(tenantId);
    guard.requireTenantActive(tenant);
    MemberDO member = support.requireMember(tenantId, memberId);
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
            : support.virtualKeyName(tenantId, memberId);
    OffsetDateTime now = DateTimes.now();
    OffsetDateTime expires = now.plusMonths(BizConstants.VIRTUAL_KEY_VALID_MONTHS);

    GatewayService.GatewayVirtualKey leftover =
        gatewayEntityService.findGatewayVirtualKeyByName(name);
    if (leftover != null) {
      gatewayService.deleteVirtualKey(leftover.id());
    }
    String teamId = null;
    String customerId = null;
    DepartmentDO dept = support.resolveMemberDepartment(member);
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
      support.cleanupGatewayKey(created.id());
      throw e;
    }
    support.markVirtualKeyPlaintextPending(memberId);
    MemberRow row = memberMapper.selectRow(tenantId, memberId);
    return support.toMemberVO(row, null, row.getVersion(), null);
  }

  /** 幂等轮换成员虚拟 Key。 */
  @Override
  public MemberVO rotateKey(String tenantId, String memberId, String idempotencyKey) {
    MemberDO acting = guard.requireConsoleAdmin(tenantId);
    return idempotencyService.execute(
        "member-rotate:" + tenantId + ":" + acting.getId() + ":" + memberId,
        idempotencyKey,
        () -> doRotate(tenantId, memberId));
  }

  /** 轮换虚拟 Key（网关不存在时按当前部门重建），一次性返回新密钥明文。 */
  private MemberVO doRotate(String tenantId, String memberId) {
    MemberDO member = support.requireMember(tenantId, memberId);
    if (!BizConstants.MEMBER_STATUS_ACTIVE.equals(member.getStatus())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "成员状态不允许此操作");
    }
    VirtualKeyDO vk = virtualKeyMapper.selectById(memberId);
    if (vk == null || !BizConstants.VK_STATUS_ACTIVE.equals(vk.getStatus())) {
      throw new BusinessException(
          ErrorCodes.TARGET_STATUS_INVALID, 422, "虚拟 Key 已停用，没有可轮换的 Key");
    }
    String gatewayId = Params.blankToNull(vk.getGatewayId());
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
    OffsetDateTime rotatedAt;
    if (rotated == null) {
      String teamId = null;
      String customerId = null;
      DepartmentDO dept = support.resolveMemberDepartment(member);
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
    support.markVirtualKeyPlaintextPending(memberId);
    MemberRow row = memberMapper.selectRow(tenantId, memberId);
    return support.toMemberVO(row, newValue, row.getVersion(), null);
  }

  /** 幂等调整成员部门。 */
  @Override
  public MemberVO changeDepartment(
      String tenantId, String memberId, MemberDepartmentRequest request, String idempotencyKey) {
    MemberDO acting = guard.requireConsoleAdmin(tenantId);
    return idempotencyService.execute(
        "member-department:" + tenantId + ":" + acting.getId() + ":" + memberId,
        idempotencyKey,
        () -> doChangeDepartment(tenantId, memberId, request));
  }

  /** 调整成员部门：先改网关 Team 归属再写本地，本地失败回滚网关。 */
  private MemberVO doChangeDepartment(
      String tenantId, String memberId, MemberDepartmentRequest request) {
    TenantDO tenant = guard.requireTenant(tenantId);
    guard.requireTenantActive(tenant);
    MemberDO member = support.requireMember(tenantId, memberId);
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
      gatewayKeyId = Params.blankToNull(vk.getGatewayId());
      if (gatewayKeyId == null) {
        GatewayService.GatewayVirtualKey existing =
            gatewayEntityService.findGatewayVirtualKeyByName(vk.getName());
        if (existing != null) {
          gatewayKeyId = existing.id();
          support.persistGatewayId(memberId, gatewayKeyId);
        }
      }
    }
    String newTeamId = gatewayEntityService.ensureTeamId(targetDept);
    String oldTeamId = null;
    String oldCustomerId = null;
    DepartmentDO oldDept = support.resolveMemberDepartment(member);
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
    return support.toMemberVO(row, null, row.getVersion(), null);
  }

  /** 幂等批量导入成员。 */
  @Override
  public ImportResultVO importMembers(String tenantId, MultipartFile file, String idempotencyKey) {
    MemberDO acting = guard.requireConsoleAdmin(tenantId);
    return idempotencyService.execute(
        "member-import:" + tenantId + ":" + acting.getId(),
        idempotencyKey,
        () -> importHandler.doImport(tenantId, file, this::provisionMember));
  }

  /** 查询主管理员与分页副管理员列表。 */
  @Override
  public AdminListVO listAdmins(String tenantId, Integer pageParam, Integer pageSizeParam) {
    return adminHandler.listAdmins(tenantId, pageParam, pageSizeParam);
  }

  /** 任命状态正常的普通成员为副管理员（仅 owner 可操作）。 */
  @Override
  public MemberVO appointAdmin(String tenantId, AdminAppointRequest request, String idempotencyKey) {
    return adminHandler.appointAdmin(tenantId, request, idempotencyKey);
  }

  /** 撤销副管理员权限恢复为普通成员（仅 owner 可操作）。 */
  @Override
  public void revokeAdmin(String tenantId, String memberId) {
    adminHandler.revokeAdmin(tenantId, memberId);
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
      throw Params.badRequest("name", "姓名不能为空");
    }
    String trimmedAccount = account == null ? "" : account.trim();
    if (!Pattern.matches(BizConstants.ACCOUNT_PATTERN, trimmedAccount)) {
      throw Params.badRequest("account", "账号要以字母开头，只能包含字母、数字、点、下划线、短横线");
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
    String memberId = IdGenerator.nextId(BizConstants.MEMBER_ID_PREFIX).toUpperCase();
    for (int i = 0; i < 5 && memberMapper.selectById(memberId) != null; i++) {
      memberId = IdGenerator.nextId(BizConstants.MEMBER_ID_PREFIX).toUpperCase();
    }
    String vkName = support.virtualKeyName(tenantId, memberId);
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
      support.cleanupGatewayKey(created.id());
      throw new BusinessException(
          ErrorCodes.CONFLICT, 409, "账号已被占用", Map.of("field", "account"));
    } catch (RuntimeException e) {
      support.cleanupGatewayKey(created.id());
      throw e;
    }
    MemberRow row = memberMapper.selectRow(tenantId, finalMemberId);
    return support.toMemberVO(row, created.value(), 1, null);
  }
}
