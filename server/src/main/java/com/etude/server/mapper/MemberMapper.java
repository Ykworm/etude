package com.etude.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.MemberRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface MemberMapper extends BaseMapper<MemberDO> {

  /** 按登录名或邮箱精确查询成员。 */
  MemberDO selectByAccountOrEmail(@Param("account") String account);

  /** 按登录账号精确查询成员。 */
  MemberDO selectByAccount(@Param("account") String account);

  /** 查询成员详情联表行（含部门名称与虚拟 Key 投影）。 */
  MemberRow selectRow(@Param("tenantId") String tenantId, @Param("memberId") String memberId);

  /** 按多条件筛选、排序并分页查询成员联表行。 */
  List<MemberRow> listRows(
      @Param("tenantId") String tenantId,
      @Param("q") String q,
      @Param("deptId") String deptId,
      @Param("status") String status,
      @Param("role") String role,
      @Param("sort") String sort,
      @Param("order") String order,
      @Param("limit") int limit,
      @Param("offset") int offset);

  /** 统计符合筛选条件的成员总数。 */
  long countRows(
      @Param("tenantId") String tenantId,
      @Param("q") String q,
      @Param("deptId") String deptId,
      @Param("status") String status,
      @Param("role") String role);

  /** 查询企业主管理员行。 */
  MemberRow selectOwnerRow(@Param("tenantId") String tenantId);

  /** 分页查询企业副管理员列表。 */
  List<MemberRow> listDeputyRows(
      @Param("tenantId") String tenantId,
      @Param("limit") int limit,
      @Param("offset") int offset);

  /** 统计企业副管理员总数。 */
  long countDeputies(@Param("tenantId") String tenantId);

  /** 统计企业成员总数。 */
  long countMembers(@Param("tenantId") String tenantId);

  /** 按角色与状态统计企业内成员数量。 */
  long countByRoleStatus(
      @Param("tenantId") String tenantId,
      @Param("role") String role,
      @Param("status") String status);
}
