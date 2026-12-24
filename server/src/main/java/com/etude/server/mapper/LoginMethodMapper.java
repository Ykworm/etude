package com.etude.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.etude.server.entity.LoginMethodDO;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface LoginMethodMapper extends BaseMapper<LoginMethodDO> {

  /** 查询企业下的全部登录与同步配置行。 */
  List<LoginMethodDO> listByTenant(@Param("tenantId") String tenantId);

  /** 查询企业下指定登录方式的配置行。 */
  LoginMethodDO selectOne(
      @Param("tenantId") String tenantId, @Param("methodId") String methodId);
}
