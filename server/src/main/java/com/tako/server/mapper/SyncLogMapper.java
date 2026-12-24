package com.tako.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tako.server.entity.SyncLogDO;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface SyncLogMapper extends BaseMapper<SyncLogDO> {

  List<SyncLogDO> listRows(
      @Param("tenantId") String tenantId,
      @Param("q") String q,
      @Param("source") String source,
      @Param("result") String result,
      @Param("order") String order,
      @Param("limit") int limit,
      @Param("offset") int offset);

  long countRows(
      @Param("tenantId") String tenantId,
      @Param("q") String q,
      @Param("source") String source,
      @Param("result") String result);
}
