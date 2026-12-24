package com.etude.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.etude.server.entity.ClientAuthCodeDO;
import java.time.OffsetDateTime;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 客户端一次性授权码。 */
@Mapper
public interface ClientAuthCodeMapper extends BaseMapper<ClientAuthCodeDO> {

  /** 清掉已过期的授权码。 */
  int deleteExpired(@Param("now") OffsetDateTime now);
}
