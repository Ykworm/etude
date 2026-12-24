package com.tako.server.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.tako.server.common.BizConstants;
import com.tako.server.common.BusinessException;
import com.tako.server.common.ErrorCodes;
import com.tako.server.common.Permissions;
import com.tako.server.dto.DocPermissionRequest;
import com.tako.server.entity.DocumentRow;
import com.tako.server.entity.MemberDO;
import com.tako.server.entity.TenantDO;
import com.tako.server.mapper.DocumentMapper;
import com.tako.server.mapper.ProjectMemberMapper;
import com.tako.server.mapper.TenantMapper;
import com.tako.server.service.DocPermissionService;
import com.tako.server.service.MemberService;
import com.tako.server.vo.DocPermissionVO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class DocPermissionServiceImpl implements DocPermissionService {

  private final MemberService memberService;
  private final DocumentMapper documentMapper;
  private final ProjectMemberMapper projectMemberMapper;
  private final TenantMapper tenantMapper;
  private final String serviceCredential;

  public DocPermissionServiceImpl(
      MemberService memberService,
      DocumentMapper documentMapper,
      ProjectMemberMapper projectMemberMapper,
      TenantMapper tenantMapper,
      @Value("${tako.internal.service-credential}") String serviceCredential) {
    this.memberService = memberService;
    this.documentMapper = documentMapper;
    this.projectMemberMapper = projectMemberMapper;
    this.tenantMapper = tenantMapper;
    this.serviceCredential = serviceCredential;
  }

  /** 校验内部服务凭据、解析员工令牌并判定文档读写权限。 */
  @Override
  public DocPermissionVO check(String headerCredential, DocPermissionRequest request) {
    String credential =
        headerCredential != null
            ? headerCredential
            : (request == null ? null : request.getServiceCredential());
    if (credential == null || !credential.equals(serviceCredential)) {
      throw new BusinessException(ErrorCodes.FORBIDDEN, 403, "服务间凭据无效");
    }
    String token = request == null ? null : request.getToken();
    String documentId = request == null ? null : request.getDocumentId();
    if (token == null || token.isBlank() || documentId == null || documentId.isBlank()) {
      throw new BusinessException(ErrorCodes.BAD_REQUEST, 400, "token 与 documentId 必填");
    }

    Object loginId = StpUtil.getLoginIdByToken(token);
    if (loginId == null) {
      throw new BusinessException(ErrorCodes.UNAUTHORIZED, 401, "员工令牌无效或已过期");
    }
    MemberDO member = memberService.getById(loginId.toString());
    if (member == null) {
      throw new BusinessException(ErrorCodes.UNAUTHORIZED, 401, "员工令牌无效或已过期");
    }
    if (!BizConstants.MEMBER_STATUS_ACTIVE.equals(member.getStatus())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "成员已停用或企业已停用");
    }
    TenantDO tenant = tenantMapper.selectById(member.getTenantId());
    if (tenant == null || BizConstants.TENANT_STATUS_DISABLED.equals(tenant.getStatus())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "成员已停用或企业已停用");
    }

    DocumentRow doc = documentMapper.selectDetail(documentId);
    if (doc == null) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "文档不存在");
    }
    if (!doc.getTenantId().equals(member.getTenantId())) {
      throw new BusinessException(ErrorCodes.TENANT_MISMATCH, 404, "不属于当前租户");
    }

    boolean admin = Permissions.isTenantAdmin(member.getRole());
    String projectRole = projectMemberMapper.selectRole(doc.getProjectId(), member.getId());
    if (!admin && projectRole == null) {
      throw new BusinessException(ErrorCodes.FORBIDDEN, 403, "该员工不是文档所属项目的成员");
    }
    boolean canWrite = Permissions.canWriteDocument(admin, projectRole);
    return new DocPermissionVO(
        member.getId(),
        member.getName(),
        true,
        canWrite,
        projectRole != null ? projectRole : BizConstants.PROJECT_ROLE_ADMIN);
  }
}
