package com.etude.server.service;

import com.etude.server.dto.LoginRequest;
import com.etude.server.dto.RefreshRequest;
import com.etude.server.vo.LoginVO;
import com.etude.server.vo.LogoutVO;
import com.etude.server.vo.RefreshVO;

/** 登录、刷新与退出。 */
public interface AuthService {

  /** 校验账号密码并创建登录会话，返回令牌与用户信息。 */
  LoginVO login(LoginRequest request);

  /** 用刷新令牌换发新的访问令牌与刷新令牌；旧刷新令牌立即作废。 */
  RefreshVO refresh(RefreshRequest request);

  /** 吊销当前登录会话及其刷新令牌。 */
  LogoutVO logout();
}
