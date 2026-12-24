package com.etude.server.service;

import com.etude.server.dto.ClientAuthorizeRequest;
import com.etude.server.dto.ClientLogoutRequest;
import com.etude.server.dto.ClientRefreshRequest;
import com.etude.server.dto.ClientTokenRequest;
import com.etude.server.vo.ClientAuthorizeVO;
import com.etude.server.vo.ClientTokenVO;
import com.etude.server.vo.LogoutVO;
import java.time.OffsetDateTime;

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

  /**
   * 校验 {@code Authorization: Bearer <accessToken>} 与 {@code X-Device-Id}。缺一、令牌无效或设备不匹配返回
   * {@code 40101}；访问令牌过期返回 {@code 40102}；成员或企业停用返回 {@code 40303}。
   */
  ClientSession requireAccess(String authorization, String deviceId);

  /** 成员停用时吊销该成员全部客户端令牌，并把设备标为已停用。 */
  void revokeMemberSessions(String memberId);

  /** 虚拟 Key 轮换或重建后，该成员各设备下次 bootstrap 再下发明文。 */
  void markVirtualKeyPlaintextPending(String memberId);

  /**
   * 若该设备本次应拿到虚拟 Key 明文则返回 {@code true}，并记下已下发。登录后首次拉取、或轮换后的下一次拉取为
   * {@code true}。
   */
  boolean takeVirtualKeyPlaintext(String deviceId, OffsetDateTime rotatedAt);
}
