package com.tako.server.web;

import cn.dev33.satoken.stp.StpUtil;
import com.tako.server.store.Store;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 登录 / 退出（FEAT-L-01-01、FEAT-L-01-04 的最小实现）。 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private final Store store;
  private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

  public AuthController(Store store) {
    this.store = store;
  }

  @PostMapping("/login")
  public Map<String, Object> login(@RequestBody Map<String, Object> body) {
    String account = body.get("account") == null ? "" : body.get("account").toString().trim();
    String password = body.get("password") == null ? "" : body.get("password").toString();
    if (account.isEmpty()) {
      throw new ApiException("40001", 400, "账号不能为空", Map.of("field", "account"));
    }
    if (password.isEmpty()) {
      throw new ApiException("40001", 400, "密码不能为空", Map.of("field", "password"));
    }

    Store.Member m = store.findMemberByAccount(account);
    if (m == null || !passwordEncoder.matches(password, m.passwordHash())) {
      throw new ApiException("40101", 401, "账号或密码错误");
    }
    if (!"正常".equals(m.status())) {
      throw new ApiException("40303", 403, "成员已停用或企业已停用");
    }

    StpUtil.login(m.id());
    String accessToken = StpUtil.getTokenValue();

    Map<String, Object> user = new LinkedHashMap<>();
    user.put("id", m.id());
    user.put("name", m.name());
    user.put("role", m.role());
    user.put("enterpriseId", m.tenantId());
    user.put("deptId", null);
    user.put("source", m.source());

    Map<String, Object> res = new LinkedHashMap<>();
    res.put("accessToken", accessToken);
    res.put("refreshToken", "rt_" + UUID.randomUUID().toString().replace("-", ""));
    res.put("tokenType", "Bearer");
    res.put("expiresIn", 86400);
    res.put("user", user);
    return res;
  }

  @PostMapping("/logout")
  public Map<String, Object> logout() {
    StpUtil.logout();
    return Map.of("loggedOut", true);
  }
}
