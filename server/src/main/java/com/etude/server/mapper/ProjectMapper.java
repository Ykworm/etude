package com.etude.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.etude.server.entity.ClientProjectRow;
import com.etude.server.entity.MemberProjectRow;
import com.etude.server.entity.ProjectDO;
import com.etude.server.entity.ProjectMemberRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ProjectMapper extends BaseMapper<ProjectDO> {

  /** 查询成员参与的项目列表及其中角色、文档数。 */
  List<ProjectMemberRow> listForMember(
      @Param("memberId") String memberId, @Param("tenantId") String tenantId);

  /** 查询成员在指定项目中的角色与项目详情（无权访问返回 null）。 */
  ProjectMemberRow selectForMember(
      @Param("projectId") String projectId,
      @Param("memberId") String memberId,
      @Param("tenantId") String tenantId);

  /** 查询成员在指定租户下参加的项目摘要（供成员详情页使用）。 */
  List<MemberProjectRow> listForMemberInTenant(
      @Param("tenantId") String tenantId, @Param("memberId") String memberId);

  /** 统计挂靠在指定部门下的项目数量。 */
  long countByDept(@Param("tenantId") String tenantId, @Param("deptId") String deptId);

  /**
   * 查询成员参加的线上项目，带部门与文档数。{@code q} 按项目名称模糊匹配，{@code status} 精确匹配；空则不过滤。
   */
  List<ClientProjectRow> listClientProjects(
      @Param("memberId") String memberId,
      @Param("tenantId") String tenantId,
      @Param("q") String q,
      @Param("status") String status);
}
