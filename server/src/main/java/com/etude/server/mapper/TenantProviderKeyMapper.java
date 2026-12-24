package com.etude.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.etude.server.entity.TenantProviderKeyDO;
import org.apache.ibatis.annotations.Mapper;

/** 供应商密钥归属表。查询列出具体字段，不使用 select *。 */
@Mapper
public interface TenantProviderKeyMapper extends BaseMapper<TenantProviderKeyDO> {}
