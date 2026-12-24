package com.tako.server.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.tako.server.common.BizConstants;
import com.tako.server.common.BusinessException;
import com.tako.server.common.ErrorCodes;
import com.tako.server.entity.MemberDO;
import com.tako.server.mapper.MemberMapper;
import com.tako.server.service.MemberService;
import org.springframework.stereotype.Service;

@Service
public class MemberServiceImpl implements MemberService {

  private final MemberMapper memberMapper;

  public MemberServiceImpl(MemberMapper memberMapper) {
    this.memberMapper = memberMapper;
  }

  @Override
  public MemberDO getById(String id) {
    return memberMapper.selectById(id);
  }

  @Override
  public MemberDO getByAccountOrEmail(String account) {
    return memberMapper.selectByAccountOrEmail(account);
  }

  @Override
  public MemberDO requireActive() {
    MemberDO member = memberMapper.selectById(StpUtil.getLoginIdAsString());
    if (member == null) {
      throw new BusinessException(ErrorCodes.UNAUTHORIZED, 401, "未登录或令牌失效");
    }
    if (!BizConstants.MEMBER_STATUS_ACTIVE.equals(member.getStatus())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "成员已停用或企业已停用");
    }
    return member;
  }
}
