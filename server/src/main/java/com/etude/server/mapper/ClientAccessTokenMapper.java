package com.etude.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.etude.server.entity.ClientAccessTokenDO;
import java.time.OffsetDateTime;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 客户端访问令牌。 */
@Mapper
public interface ClientAccessTokenMapper extends BaseMapper<ClientAccessTokenDO> {

  /** 吊销某成员的全部访问令牌。 */
  int deleteByMemberId(@Param("memberId") String memberId);

  /** 吊销某设备上的访问令牌。 */
  int deleteByDeviceId(@Param("deviceId") String deviceId);

  /** 清掉已过期的访问令牌。 */
  int deleteExpired(@Param("now") OffsetDateTime now);
}
