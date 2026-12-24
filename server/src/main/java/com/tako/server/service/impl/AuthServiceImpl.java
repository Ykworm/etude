package com.tako.server.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.tako.server.common.BizConstants;
import com.tako.server.common.BusinessException;
import com.tako.server.common.DateTimes;
import com.tako.server.common.ErrorCodes;
import com.tako.server.dto.LoginRequest;
import com.tako.server.entity.LoginMethodDO;
import com.tako.server.entity.MemberDO;
import com.tako.server.entity.TenantDO;
import com.tako.server.mapper.LoginMethodMapper;
import com.tako.server.mapper.MemberMapper;
import com.tako.server.mapper.TenantMapper;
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
  private final MemberMapper memberMapper;
  private final TenantMapper tenantMapper;
  private final LoginMethodMapper loginMethodMapper;
  private final PasswordEncoder passwordEncoder;

  public AuthServiceImpl(
      MemberService memberService,
      MemberMapper memberMapper,
      TenantMapper tenantMapper,
      LoginMethodMapper loginMethodMapper,
      PasswordEncoder passwordEncoder) {
    this.memberService = memberService;
    this.memberMapper = memberMapper;
    this.tenantMapper = tenantMapper;
    this.loginMethodMapper = loginMethodMapper;
    this.passwordEncoder = passwordEncoder;
  }

  /** 校验账号密码、成员及企业状态并创建网页登录会话。 */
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
    TenantDO tenant = tenantMapper.selectById(member.getTenantId());
    if (tenant == null || BizConstants.TENANT_STATUS_DISABLED.equals(tenant.getStatus())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "成员已停用或企业已停用");
    }
    LoginMethodDO passwordMethod =
        loginMethodMapper.selectOne(member.getTenantId(), BizConstants.METHOD_PASSWORD);
    if (passwordMethod != null && Boolean.FALSE.equals(passwordMethod.getEnabled())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "账号密码登录已关闭");
    }

    StpUtil.login(member.getId());
    memberMapper.update(
        null,
        new UpdateWrapper<MemberDO>()
            .eq("id", member.getId())
            .set("last_login_at", DateTimes.now()));
    UserVO user =
        new UserVO(
            member.getId(),
            member.getName(),
            member.getRole(),
            member.getTenantId(),
            member.getDeptId(),
            member.getSource());
    return new LoginVO(
        StpUtil.getTokenValue(),
        "rt_" + UUID.randomUUID().toString().replace("-", ""),
        "Bearer",
        TOKEN_EXPIRES_IN,
        user);
  }

  /** 注销当前登录会话。 */
  @Override
  public LogoutVO logout() {
    StpUtil.logout();
    return new LogoutVO(true);
  }
}
