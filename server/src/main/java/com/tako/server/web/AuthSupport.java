package com.tako.server.web;

import cn.dev33.satoken.stp.StpUtil;
import com.tako.server.store.Store;
import org.springframework.stereotype.Component;

@Component
public class AuthSupport {

  private final Store store;

  public AuthSupport(Store store) {
    this.store = store;
  }

  /** 当前登录且状态「正常」的成员；令牌失效 40101，成员停用 40303。 */
  public Store.Member requireActive() {
    Store.Member m = store.findMember(StpUtil.getLoginIdAsString());
    if (m == null) {
      throw new ApiException("40101", 401, "未登录或令牌失效");
    }
    if (!"正常".equals(m.status())) {
      throw new ApiException("40303", 403, "成员已停用或企业已停用");
    }
    return m;
  }
}
