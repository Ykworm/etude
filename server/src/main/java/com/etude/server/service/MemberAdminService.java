package com.etude.server.service;

import com.etude.server.dto.AdminAppointRequest;
import com.etude.server.dto.MemberCreateRequest;
import com.etude.server.dto.MemberDepartmentRequest;
import com.etude.server.dto.MemberListQuery;
import com.etude.server.vo.AdminListVO;
import com.etude.server.vo.ImportResultVO;
import com.etude.server.vo.MemberListVO;
import com.etude.server.vo.MemberProjectListVO;
import com.etude.server.vo.MemberVO;
import org.springframework.web.multipart.MultipartFile;

/** 成员、管理员与批量导入（企业控制台 A-02 / A-03 / A-04 / A-06）。 */
public interface MemberAdminService {

  /** 按关键词、部门、状态、角色分页查询成员列表。 */
  MemberListVO listMembers(String tenantId, MemberListQuery query);

  /** 查询成员详情、虚拟 Key 状态及近 30 天用量汇总。 */
  MemberVO getMember(String tenantId, String memberId);

  /** 查询成员参与的本企业线上项目列表。 */
  MemberProjectListVO listMemberProjects(String tenantId, String memberId);

  /** 手动创建成员并在网关生成虚拟 Key（一次性返回明文）。 */
  MemberVO createMember(String tenantId, MemberCreateRequest request, String idempotencyKey);

  /** 停用成员：先本地置为停用中并吊销登录态，再置停用并删除网关虚拟 Key。 */
  MemberVO deactivateMember(String tenantId, String memberId, String idempotencyKey);

  /** 启用成员：在网关重建虚拟 Key 后恢复为正常状态。 */
  MemberVO activateMember(String tenantId, String memberId, String idempotencyKey);

  /** 轮换成员虚拟 Key，一次性返回新密钥明文。 */
  MemberVO rotateKey(String tenantId, String memberId, String idempotencyKey);

  /** 调整成员所属部门并同步更新网关 Team 归属（失败回滚网关）。 */
  MemberVO changeDepartment(
      String tenantId, String memberId, MemberDepartmentRequest request, String idempotencyKey);

  /** 解析 CSV/XLSX 文件并逐行独立导入成员，返回成功与失败明细。 */
  ImportResultVO importMembers(String tenantId, MultipartFile file, String idempotencyKey);

  /** 查询企业主管理员及分页的副管理员列表。 */
  AdminListVO listAdmins(String tenantId, Integer page, Integer pageSize);

  /** 任命状态正常的普通成员为副管理员（仅 owner 可调用）。 */
  MemberVO appointAdmin(String tenantId, AdminAppointRequest request, String idempotencyKey);

  /** 撤销副管理员身份恢复为普通成员（仅 owner 可调用）。 */
  void revokeAdmin(String tenantId, String memberId);
}
