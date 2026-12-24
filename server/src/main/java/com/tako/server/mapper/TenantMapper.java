package com.tako.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tako.server.entity.TenantDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface TenantMapper extends BaseMapper<TenantDO> {}
