package com.tako.server.service;

import com.tako.server.dto.ClientAuthorizeRequest;
import com.tako.server.vo.ClientAuthorizeVO;

/** 客户端登录：授权码签发（换令牌、刷新、退出后续补）。 */
public interface ClientAuthService {

  /** 网页已登录成员确认授权，签发一次性短期授权码。 */
  ClientAuthorizeVO authorize(ClientAuthorizeRequest request);
}
