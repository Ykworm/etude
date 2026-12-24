package com.etude.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.etude.server.entity.DocLockDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface DocLockMapper extends BaseMapper<DocLockDO> {

  /** 仅删除指定文档且当前归属该持锁人的写锁记录。 */
  int deleteByDocumentAndHolder(
      @Param("documentId") String documentId, @Param("holderId") String holderId);
}
