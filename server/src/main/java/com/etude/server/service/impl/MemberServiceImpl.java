package com.etude.server.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.ErrorCodes;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.TenantDO;
import com.etude.server.mapper.MemberMapper;
import com.etude.server.mapper.TenantMapper;
import com.etude.server.service.MemberService;
import org.springframework.stereotype.Service;

@Service
public class MemberServiceImpl implements MemberService {

  private final MemberMapper memberMapper;
  private final TenantMapper tenantMapper;

  public MemberServiceImpl(MemberMapper memberMapper, TenantMapper tenantMapper) {
    this.memberMapper = memberMapper;
    this.tenantMapper = tenantMapper;
  }

  /** 按主键查询成员信息。 */
  @Override
  public MemberDO getById(String id) {
    return memberMapper.selectById(id);
  }

  /** 按登录名或邮箱查询成员信息。 */
  @Override
  public MemberDO getByAccountOrEmail(String account) {
    return memberMapper.selectByAccountOrEmail(account);
  }

  /** 获取当前已登录且成员及企业状态均正常的成员实体。 */
  @Override
  public MemberDO requireActive() {
    MemberDO member = memberMapper.selectById(StpUtil.getLoginIdAsString());
    if (member == null) {
      throw new BusinessException(ErrorCodes.UNAUTHORIZED, 401, "未登录或令牌失效");
    }
    if (!BizConstants.MEMBER_STATUS_ACTIVE.equals(member.getStatus())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "成员已停用或企业已停用");
    }
    TenantDO tenant = tenantMapper.selectById(member.getTenantId());
    if (tenant == null || BizConstants.TENANT_STATUS_DISABLED.equals(tenant.getStatus())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "成员已停用或企业已停用");
    }
    return member;
  }
}
