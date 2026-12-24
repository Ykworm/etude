package com.tako.server.mapper;

import com.tako.server.entity.ProjectRoleCountRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 项目成员表是复合主键，查询全部走自定义 SQL，不走 BaseMapper 的 ById 方法。 */
@Mapper
public interface ProjectMemberMapper {

  String selectRole(@Param("projectId") String projectId, @Param("memberId") String memberId);

  ProjectRoleCountRow countByRole(@Param("projectId") String projectId);
}
