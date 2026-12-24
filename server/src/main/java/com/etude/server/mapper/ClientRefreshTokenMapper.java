package com.etude.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.etude.server.entity.ClientRefreshTokenDO;
import java.time.OffsetDateTime;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 客户端刷新令牌。 */
@Mapper
public interface ClientRefreshTokenMapper extends BaseMapper<ClientRefreshTokenDO> {

  /** 吊销某成员的全部刷新令牌。 */
  int deleteByMemberId(@Param("memberId") String memberId);

  /** 吊销某设备上的刷新令牌。 */
  int deleteByDeviceId(@Param("deviceId") String deviceId);

  /** 清掉已过期的刷新令牌。 */
  int deleteExpired(@Param("now") OffsetDateTime now);
}
