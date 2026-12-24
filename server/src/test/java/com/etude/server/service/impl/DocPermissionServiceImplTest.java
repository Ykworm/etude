package com.etude.server.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.ErrorCodes;
import com.etude.server.dto.DocPermissionRequest;
import com.etude.server.entity.DocumentRow;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.TenantDO;
import com.etude.server.mapper.DocumentMapper;
import com.etude.server.mapper.ProjectMemberMapper;
import com.etude.server.mapper.TenantMapper;
import com.etude.server.service.MemberService;
import com.etude.server.vo.DocPermissionVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class DocPermissionServiceImplTest {

  private MemberService memberService;
  private DocumentMapper documentMapper;
  private ProjectMemberMapper projectMemberMapper;
  private TenantMapper tenantMapper;
  private DocPermissionServiceImpl service;

  @BeforeEach
  void setUp() {
    memberService = mock(MemberService.class);
    documentMapper = mock(DocumentMapper.class);
    projectMemberMapper = mock(ProjectMemberMapper.class);
    tenantMapper = mock(TenantMapper.class);
    service =
        new DocPermissionServiceImpl(
            memberService, documentMapper, projectMemberMapper, tenantMapper, "cred-123");
  }

  @Test
  void rejectsWhenTenantIsDisabled() {
    MemberDO member = activeMember();
    TenantDO disabledTenant = new TenantDO();
    disabledTenant.setId("E-1001");
    disabledTenant.setStatus(BizConstants.TENANT_STATUS_DISABLED);
    when(memberService.getById("M-1")).thenReturn(member);
    when(tenantMapper.selectById("E-1001")).thenReturn(disabledTenant);

    try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
      stp.when(() -> StpUtil.getLoginIdByToken("tok-1")).thenReturn("M-1");
      BusinessException ex =
          assertThrows(
              BusinessException.class,
              () -> service.check("cred-123", request("tok-1", "DOC-1")));
      assertEquals(ErrorCodes.STATUS_DENIED, ex.getCode());
      assertEquals(403, ex.getHttpStatus());
    }
  }

  @Test
  void grantsWriteAccessForActiveProjectMemberInActiveTenant() {
    MemberDO member = activeMember();
    TenantDO activeTenant = new TenantDO();
    activeTenant.setId("E-1001");
    activeTenant.setStatus(BizConstants.TENANT_STATUS_ACTIVE);
    DocumentRow doc = new DocumentRow();
    doc.setId("DOC-1");
    doc.setTenantId("E-1001");
    doc.setProjectId("P-1");

    when(memberService.getById("M-1")).thenReturn(member);
    when(tenantMapper.selectById("E-1001")).thenReturn(activeTenant);
    when(documentMapper.selectDetail("DOC-1")).thenReturn(doc);
    when(projectMemberMapper.selectRole("P-1", "M-1")).thenReturn(BizConstants.PROJECT_ROLE_MEMBER);

    try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
      stp.when(() -> StpUtil.getLoginIdByToken("tok-1")).thenReturn("M-1");
      DocPermissionVO vo = service.check("cred-123", request("tok-1", "DOC-1"));
      assertTrue(vo.canRead());
      assertTrue(vo.canWrite());
      assertEquals("M-1", vo.userId());
    }
  }

  private static MemberDO activeMember() {
    MemberDO member = new MemberDO();
    member.setId("M-1");
    member.setName("张三");
    member.setTenantId("E-1001");
    member.setRole(BizConstants.ROLE_MEMBER);
    member.setStatus(BizConstants.MEMBER_STATUS_ACTIVE);
    return member;
  }

  private static DocPermissionRequest request(String token, String docId) {
    DocPermissionRequest req = new DocPermissionRequest();
    req.setToken(token);
    req.setDocumentId(docId);
    return req;
  }
}
