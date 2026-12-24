package com.tako.server.service;

import com.tako.server.dto.ClientAuthorizeRequest;
import com.tako.server.dto.ClientLogoutRequest;
import com.tako.server.dto.ClientRefreshRequest;
import com.tako.server.dto.ClientTokenRequest;
import com.tako.server.vo.ClientAuthorizeVO;
import com.tako.server.vo.ClientTokenVO;
import com.tako.server.vo.LogoutVO;

/** 客户端登录：授权码签发、换令牌、刷新轮换与退出。 */
public interface ClientAuthService {

  /** 网页已登录成员确认授权，签发一次性短期授权码。 */
  ClientAuthorizeVO authorize(ClientAuthorizeRequest request);

  /** 免登录：用授权码 + deviceId + PKCE code_verifier 换取访问令牌与刷新令牌。 */
  ClientTokenVO token(ClientTokenRequest request);

  /** 免登录：旧 refreshToken 一次性轮换为新令牌对，旧令牌立即作废。 */
  ClientTokenVO refresh(ClientRefreshRequest request);

  /** 免登录：吊销该设备的访问令牌与刷新令牌。 */
  LogoutVO logout(ClientLogoutRequest request);
}
