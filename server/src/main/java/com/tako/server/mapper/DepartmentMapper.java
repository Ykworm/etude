package com.tako.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tako.server.entity.DepartmentDO;
import com.tako.server.entity.DepartmentRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface DepartmentMapper extends BaseMapper<DepartmentDO> {

  List<DepartmentRow> listRows(@Param("tenantId") String tenantId);

  DepartmentRow selectRow(
      @Param("tenantId") String tenantId, @Param("departmentId") String departmentId);

  DepartmentRow selectRowByGatewayTeamId(
      @Param("tenantId") String tenantId, @Param("gatewayTeamId") String gatewayTeamId);

  long countByName(
      @Param("tenantId") String tenantId,
      @Param("name") String name,
      @Param("excludeId") String excludeId);
}
