package com.tako.server.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.tako.server.common.BizConstants;
import com.tako.server.common.BusinessException;
import com.tako.server.common.ErrorCodes;
import com.tako.server.dto.LoginRequest;
import com.tako.server.entity.MemberDO;
import com.tako.server.service.AuthService;
import com.tako.server.service.MemberService;
import com.tako.server.vo.LoginVO;
import com.tako.server.vo.LogoutVO;
import com.tako.server.vo.UserVO;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthServiceImpl implements AuthService {

  private static final int TOKEN_EXPIRES_IN = 86400;

  private final MemberService memberService;
  private final PasswordEncoder passwordEncoder;

  public AuthServiceImpl(MemberService memberService, PasswordEncoder passwordEncoder) {
    this.memberService = memberService;
    this.passwordEncoder = passwordEncoder;
  }

  @Override
  public LoginVO login(LoginRequest request) {
    String account = request.getAccount().trim();
    MemberDO member = memberService.getByAccountOrEmail(account);
    if (member == null
        || !passwordEncoder.matches(request.getPassword(), member.getPasswordHash())) {
      throw new BusinessException(ErrorCodes.UNAUTHORIZED, 401, "账号或密码错误");
    }
    if (!BizConstants.MEMBER_STATUS_ACTIVE.equals(member.getStatus())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "成员已停用或企业已停用");
    }

    StpUtil.login(member.getId());
    UserVO user =
        new UserVO(
            member.getId(),
            member.getName(),
            member.getRole(),
            member.getTenantId(),
            null,
            member.getSource());
    return new LoginVO(
        StpUtil.getTokenValue(),
        "rt_" + UUID.randomUUID().toString().replace("-", ""),
        "Bearer",
        TOKEN_EXPIRES_IN,
        user);
  }

  @Override
  public LogoutVO logout() {
    StpUtil.logout();
    return new LogoutVO(true);
  }
}
