package com.tako.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tako.server.entity.LoginMethodDO;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface LoginMethodMapper extends BaseMapper<LoginMethodDO> {

  List<LoginMethodDO> listByTenant(@Param("tenantId") String tenantId);

  LoginMethodDO selectOne(
      @Param("tenantId") String tenantId, @Param("methodId") String methodId);
}
