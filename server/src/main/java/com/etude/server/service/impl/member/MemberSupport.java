package com.etude.server.service.impl.member;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.DateTimes;
import com.etude.server.common.ErrorCodes;
import com.etude.server.common.Params;
import com.etude.server.entity.DepartmentDO;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.MemberRow;
import com.etude.server.entity.VirtualKeyDO;
import com.etude.server.mapper.DepartmentMapper;
import com.etude.server.mapper.MemberMapper;
import com.etude.server.mapper.VirtualKeyMapper;
import com.etude.server.service.ClientAuthService;
import com.etude.server.service.GatewayService;
import com.etude.server.vo.MemberUsageVO;
import com.etude.server.vo.MemberVO;
import com.etude.server.vo.VirtualKeyVO;
import java.util.List;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** 成员管理公共支撑组件：查询校验、VO 组装、虚拟 Key 与会话清理。 */
@Component
public class MemberSupport {

  private static final Logger log = LoggerFactory.getLogger(MemberSupport.class);
  public static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

  private final MemberMapper memberMapper;
  private final DepartmentMapper departmentMapper;
  private final VirtualKeyMapper virtualKeyMapper;
  private final GatewayService gatewayService;
  private final ClientAuthService clientAuthService;

  public MemberSupport(
      MemberMapper memberMapper,
      DepartmentMapper departmentMapper,
      VirtualKeyMapper virtualKeyMapper,
      GatewayService gatewayService,
      ClientAuthService clientAuthService) {
    this.memberMapper = memberMapper;
    this.departmentMapper = departmentMapper;
    this.virtualKeyMapper = virtualKeyMapper;
    this.gatewayService = gatewayService;
    this.clientAuthService = clientAuthService;
  }

  /** 校验成员存在且属于当前企业。 */
  public MemberDO requireMember(String tenantId, String memberId) {
    MemberDO member = memberMapper.selectById(memberId);
    if (member == null) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "成员不存在");
    }
    if (!tenantId.equals(member.getTenantId())) {
      throw new BusinessException(ErrorCodes.TENANT_MISMATCH, 404, "成员不属于本企业");
    }
    return member;
  }

  /** 解析成员所属有效部门（跨企业或不存在时返回 null）。 */
  public DepartmentDO resolveMemberDepartment(MemberDO member) {
    String deptId = Params.blankToNull(member.getDeptId());
    if (deptId == null) {
      return null;
    }
    DepartmentDO dept = departmentMapper.selectById(deptId);
    if (dept == null || !member.getTenantId().equals(dept.getTenantId())) {
      return null;
    }
    return dept;
  }

  /** 按名称查找企业内部门。 */
  public DepartmentDO findDepartmentByName(String tenantId, String name) {
    List<DepartmentDO> list =
        departmentMapper.selectList(
            new QueryWrapper<DepartmentDO>()
                .eq("tenant_id", tenantId)
                .eq("name", name)
                .last("limit 1"));
    return list.isEmpty() ? null : list.get(0);
  }

  /** 将成员查询行对象组装为对外 MemberVO。 */
  public MemberVO toMemberVO(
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

  /** 生成成员在网关侧的稳定虚拟 Key 名称。 */
  public String virtualKeyName(String tenantId, String memberId) {
    return BizConstants.VIRTUAL_KEY_PREFIX
        + tenantId.replace("-", "")
        + "-"
        + memberId.replace("-", "");
  }

  /** 踢出成员网页登录态与客户端会话（异常只记录告警，不阻断停用流程）。 */
  public void revokeTokens(String memberId) {
    try {
      StpUtil.logout(memberId);
    } catch (RuntimeException e) {
      log.warn("revoke login tokens failed: member={}", memberId);
    }
    try {
      clientAuthService.revokeMemberSessions(memberId);
    } catch (RuntimeException e) {
      log.warn("revoke client sessions failed: member={}", memberId);
    }
  }

  /** 虚拟 Key 轮换或重建后，客户端下次 bootstrap 再取明文。 */
  public void markVirtualKeyPlaintextPending(String memberId) {
    try {
      clientAuthService.markVirtualKeyPlaintextPending(memberId);
    } catch (RuntimeException e) {
      log.warn("mark virtual key plaintext pending failed: member={}", memberId);
    }
  }

  /** 将网关虚拟 Key ID 写回本地 virtual_key 表。 */
  public void persistGatewayId(String memberId, String gatewayId) {
    virtualKeyMapper.update(
        null,
        new UpdateWrapper<VirtualKeyDO>()
            .eq("member_id", memberId)
            .set("gateway_id", gatewayId));
  }

  /** 补偿清理刚创建的网关虚拟 Key。 */
  public void cleanupGatewayKey(String gatewayId) {
    try {
      gatewayService.deleteVirtualKey(gatewayId);
    } catch (RuntimeException e) {
      log.warn("gateway virtual key cleanup failed: {}", gatewayId);
    }
  }
}
