package com.etude.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.etude.server.entity.DepartmentDO;
import com.etude.server.entity.DepartmentRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface DepartmentMapper extends BaseMapper<DepartmentDO> {

  /** 查询企业下全部部门及负责人、成员数统计。 */
  List<DepartmentRow> listRows(@Param("tenantId") String tenantId);

  /** 查询单个部门详情及成员数统计。 */
  DepartmentRow selectRow(
      @Param("tenantId") String tenantId, @Param("departmentId") String departmentId);

  /** 按网关 Team ID 反查本地部门行。 */
  DepartmentRow selectRowByGatewayTeamId(
      @Param("tenantId") String tenantId, @Param("gatewayTeamId") String gatewayTeamId);

  /** 统计企业内同名部门数（可排除指定部门 ID）。 */
  long countByName(
      @Param("tenantId") String tenantId,
      @Param("name") String name,
      @Param("excludeId") String excludeId);
}
