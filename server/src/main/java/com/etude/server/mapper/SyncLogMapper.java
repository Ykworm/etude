package com.etude.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.etude.server.entity.SyncLogDO;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface SyncLogMapper extends BaseMapper<SyncLogDO> {

  /** 按条件筛选并分页查询组织同步日志。 */
  List<SyncLogDO> listRows(
      @Param("tenantId") String tenantId,
      @Param("q") String q,
      @Param("source") String source,
      @Param("result") String result,
      @Param("order") String order,
      @Param("limit") int limit,
      @Param("offset") int offset);

  /** 统计符合筛选条件的同步日志总数。 */
  long countRows(
      @Param("tenantId") String tenantId,
      @Param("q") String q,
      @Param("source") String source,
      @Param("result") String result);
}
