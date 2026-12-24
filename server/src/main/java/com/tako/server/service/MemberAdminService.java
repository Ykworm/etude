package com.tako.server.service;

import com.tako.server.dto.AdminAppointRequest;
import com.tako.server.dto.MemberCreateRequest;
import com.tako.server.dto.MemberDepartmentRequest;
import com.tako.server.dto.MemberListQuery;
import com.tako.server.vo.AdminListVO;
import com.tako.server.vo.ImportResultVO;
import com.tako.server.vo.MemberListVO;
import com.tako.server.vo.MemberProjectListVO;
import com.tako.server.vo.MemberVO;
import org.springframework.web.multipart.MultipartFile;

/** 成员、管理员与批量导入（企业控制台 A-02 / A-03 / A-04 / A-06）。 */
public interface MemberAdminService {

  MemberListVO listMembers(String tenantId, MemberListQuery query);

  MemberVO getMember(String tenantId, String memberId);

  MemberProjectListVO listMemberProjects(String tenantId, String memberId);

  MemberVO createMember(String tenantId, MemberCreateRequest request, String idempotencyKey);

  MemberVO deactivateMember(String tenantId, String memberId, String idempotencyKey);

  MemberVO activateMember(String tenantId, String memberId, String idempotencyKey);

  MemberVO rotateKey(String tenantId, String memberId, String idempotencyKey);

  MemberVO changeDepartment(
      String tenantId, String memberId, MemberDepartmentRequest request, String idempotencyKey);

  ImportResultVO importMembers(String tenantId, MultipartFile file, String idempotencyKey);

  AdminListVO listAdmins(String tenantId, Integer page, Integer pageSize);

  MemberVO appointAdmin(String tenantId, AdminAppointRequest request, String idempotencyKey);

  void revokeAdmin(String tenantId, String memberId);
}
