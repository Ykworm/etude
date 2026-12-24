package com.etude.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.etude.server.entity.ClientDeviceDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 客户端设备登记。 */
@Mapper
public interface ClientDeviceMapper extends BaseMapper<ClientDeviceDO> {

  /** 成员停用时把该成员名下设备标为已停用。 */
  int disableByMemberId(@Param("memberId") String memberId, @Param("status") String status);

  /** 虚拟 Key 轮换或重建后，下次 bootstrap 再下发明文。 */
  int markPlaintextPendingByMemberId(@Param("memberId") String memberId);
}
