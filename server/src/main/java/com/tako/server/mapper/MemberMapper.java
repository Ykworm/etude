package com.tako.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tako.server.entity.MemberDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface MemberMapper extends BaseMapper<MemberDO> {

  MemberDO selectByAccountOrEmail(@Param("account") String account);
}
