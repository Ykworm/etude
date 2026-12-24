package com.tako.server.web;

import cn.dev33.satoken.stp.StpUtil;
import com.tako.server.store.Store;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 服务间接口：在线文档服务的协作连接鉴权回调（FEAT-A-15-8）。
 * 用服务间凭据校验调用方；员工令牌用来判定身份与项目角色。
 */
@RestController
@RequestMapping("/api/internal")
public class InternalController {

  private final Store store;

  @Value("${tako.internal.service-credential}")
  private String serviceCredential;

  public InternalController(Store store) {
    this.store = store;
  }

  @PostMapping("/doc-permissions")
  public Map<String, Object> docPermissions(
      @RequestHeader(value = "X-Service-Credential", required = false) String headerCredential,
      @RequestBody Map<String, Object> body) {
    String credential =
        headerCredential != null
            ? headerCredential
            : (body.get("serviceCredential") == null ? null : body.get("serviceCredential").toString());
    if (credential == null || !credential.equals(serviceCredential)) {
      throw new ApiException("40301", 403, "服务间凭据无效");
    }
    String token = body.get("token") == null ? null : body.get("token").toString();
    String documentId = body.get("documentId") == null ? null : body.get("documentId").toString();
    if (token == null || token.isBlank() || documentId == null || documentId.isBlank()) {
      throw new ApiException("40001", 400, "token 与 documentId 必填");
    }

    Object loginId = StpUtil.getLoginIdByToken(token);
    if (loginId == null) {
      throw new ApiException("40101", 401, "员工令牌无效或已过期");
    }
    Store.Member m = store.findMember(loginId.toString());
    if (m == null) {
      throw new ApiException("40101", 401, "员工令牌无效或已过期");
    }
    if (!"正常".equals(m.status())) {
      throw new ApiException("40303", 403, "成员已停用或企业已停用");
    }

    Store.Doc doc = store.findDoc(documentId);
    if (doc == null) {
      throw new ApiException("40401", 404, "文档不存在");
    }
    if (!doc.tenantId().equals(m.tenantId())) {
      throw new ApiException("40402", 404, "不属于当前租户");
    }

    boolean admin = "owner".equals(m.role()) || "deputy".equals(m.role());
    String projectRole = store.projectRole(doc.projectId(), m.id());
    if (!admin && projectRole == null) {
      throw new ApiException("40301", 403, "该员工不是文档所属项目的成员");
    }
    boolean canWrite = admin || "负责人".equals(projectRole) || "成员".equals(projectRole);

    Map<String, Object> res = new LinkedHashMap<>();
    res.put("userId", m.id());
    res.put("userName", m.name());
    res.put("canRead", true);
    res.put("canWrite", canWrite);
    res.put("role", projectRole != null ? projectRole : "管理员");
    return res;
  }
}
