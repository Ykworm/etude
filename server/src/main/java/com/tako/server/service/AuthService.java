package com.tako.server.service;

import com.tako.server.dto.LoginRequest;
import com.tako.server.vo.LoginVO;
import com.tako.server.vo.LogoutVO;

/** 登录与退出。 */
public interface AuthService {

  /** 校验账号密码并创建登录会话，返回令牌与用户信息。 */
  LoginVO login(LoginRequest request);

  /** 吊销当前登录会话。 */
  LogoutVO logout();
}
