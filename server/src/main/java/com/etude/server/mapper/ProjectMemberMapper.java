package com.etude.server.mapper;

import com.etude.server.entity.ProjectRoleCountRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 项目成员表是复合主键，查询全部走自定义 SQL，不走 BaseMapper 的 ById 方法。 */
@Mapper
public interface ProjectMemberMapper {

  /** 查询成员在指定项目中的角色（负责人/成员/只读）。 */
  String selectRole(@Param("projectId") String projectId, @Param("memberId") String memberId);

  /** 统计项目内可编辑与只读成员人数。 */
  ProjectRoleCountRow countByRole(@Param("projectId") String projectId);
}
