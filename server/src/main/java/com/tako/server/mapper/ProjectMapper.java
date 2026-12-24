package com.tako.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tako.server.entity.MemberProjectRow;
import com.tako.server.entity.ProjectDO;
import com.tako.server.entity.ProjectMemberRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ProjectMapper extends BaseMapper<ProjectDO> {

  List<ProjectMemberRow> listForMember(
      @Param("memberId") String memberId, @Param("tenantId") String tenantId);

  ProjectMemberRow selectForMember(
      @Param("projectId") String projectId,
      @Param("memberId") String memberId,
      @Param("tenantId") String tenantId);

  List<MemberProjectRow> listForMemberInTenant(
      @Param("tenantId") String tenantId, @Param("memberId") String memberId);

  long countByDept(@Param("tenantId") String tenantId, @Param("deptId") String deptId);
}
