package com.etude.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.etude.server.entity.DocumentDO;
import com.etude.server.entity.DocumentRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface DocumentMapper extends BaseMapper<DocumentDO> {

  /** 查询成员在租户内可见的在线文档列表（管理员可看全租户）。 */
  List<DocumentRow> listVisible(
      @Param("tenantId") String tenantId,
      @Param("memberId") String memberId,
      @Param("admin") boolean admin,
      @Param("projectId") String projectId,
      @Param("q") String q);

  /** 查询文档元信息、所属项目与当前写锁状态。 */
  DocumentRow selectDetail(@Param("documentId") String documentId);
}
