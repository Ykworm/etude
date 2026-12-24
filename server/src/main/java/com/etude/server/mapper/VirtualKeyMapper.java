package com.etude.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.etude.server.entity.VirtualKeyDO;
import org.apache.ibatis.annotations.Mapper;

/** 虚拟 Key 投影表，主键是 member_id，按成员查改直接走 BaseMapper 的 ById 方法。 */
@Mapper
public interface VirtualKeyMapper extends BaseMapper<VirtualKeyDO> {}
