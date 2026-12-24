package com.tako.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tako.server.entity.DocLockDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface DocLockMapper extends BaseMapper<DocLockDO> {

  int deleteByDocumentAndHolder(
      @Param("documentId") String documentId, @Param("holderId") String holderId);
}
