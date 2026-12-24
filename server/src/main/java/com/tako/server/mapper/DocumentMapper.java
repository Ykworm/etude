package com.tako.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tako.server.entity.DocumentDO;
import com.tako.server.entity.DocumentRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface DocumentMapper extends BaseMapper<DocumentDO> {

  List<DocumentRow> listVisible(
      @Param("tenantId") String tenantId,
      @Param("memberId") String memberId,
      @Param("admin") boolean admin,
      @Param("projectId") String projectId,
      @Param("q") String q);

  DocumentRow selectDetail(@Param("documentId") String documentId);
}
