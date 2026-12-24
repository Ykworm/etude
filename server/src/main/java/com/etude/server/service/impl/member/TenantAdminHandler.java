package com.etude.server.service.impl.member;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.DateTimes;
import com.etude.server.common.ErrorCodes;
import com.etude.server.common.Params;
import com.etude.server.dto.AdminAppointRequest;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.MemberRow;
import com.etude.server.mapper.MemberMapper;
import com.etude.server.service.IdempotencyService;
import com.etude.server.service.TenantGuardService;
import com.etude.server.vo.AdminListVO;
import com.etude.server.vo.AdminOwnerVO;
import com.etude.server.vo.DeputyListVO;
import com.etude.server.vo.DeputyVO;
import com.etude.server.vo.MemberVO;
import com.etude.server.vo.PageVO;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** 企业管理员查询与副管理员任免处理器。 */
@Component
public class TenantAdminHandler {

  private final TenantGuardService guard;
  private final MemberMapper memberMapper;
  private final TransactionTemplate transactionTemplate;
  private final IdempotencyService idempotencyService;
  private final MemberSupport support;

  public TenantAdminHandler(
      TenantGuardService guard,
      MemberMapper memberMapper,
      TransactionTemplate transactionTemplate,
      IdempotencyService idempotencyService,
      MemberSupport support) {
    this.guard = guard;
    this.memberMapper = memberMapper;
    this.transactionTemplate = transactionTemplate;
    this.idempotencyService = idempotencyService;
    this.support = support;
  }

  /** 查询主管理员与分页副管理员列表。 */
  public AdminListVO listAdmins(String tenantId, Integer pageParam, Integer pageSizeParam) {
    guard.requireConsoleAdmin(tenantId);
    int page = Params.pageOf(pageParam, "page");
    int pageSize = Params.pageSizeOf(pageSizeParam, BizConstants.MEMBER_PAGE_SIZE, "pageSize");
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

  /** 任命状态正常的普通成员为副管理员（仅 owner 可操作）。 */
  public MemberVO appointAdmin(String tenantId, AdminAppointRequest request, String idempotencyKey) {
    MemberDO acting = guard.requireOwner(tenantId);
    return idempotencyService.execute(
        "admin-appoint:" + tenantId + ":" + acting.getId(),
        idempotencyKey,
        () -> {
          MemberDO target = support.requireMember(tenantId, request.getMemberId().trim());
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
          return support.toMemberVO(row, null, row.getVersion(), null);
        });
  }

  /** 撤销副管理员权限恢复为普通成员（仅 owner 可操作）。 */
  public void revokeAdmin(String tenantId, String memberId) {
    guard.requireOwner(tenantId);
    MemberDO target = support.requireMember(tenantId, memberId);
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
}
