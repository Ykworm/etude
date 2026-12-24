package com.tako.server.service;

import com.tako.server.dto.LoginRequest;
import com.tako.server.vo.LoginVO;
import com.tako.server.vo.LogoutVO;

/** 登录与退出。 */
public interface AuthService {

  LoginVO login(LoginRequest request);

  LogoutVO logout();
}
