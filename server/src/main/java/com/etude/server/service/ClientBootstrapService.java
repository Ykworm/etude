package com.etude.server.service;

import com.etude.server.vo.ClientBootstrapVO;

/** 客户端启动配置：校验访问令牌后一次下发企业、成员、虚拟 Key、模型与项目摘要。 */
public interface ClientBootstrapService {

  /**
   * 拉取 bootstrap 快照。{@code full} 目前忽略，始终返回完整快照（增量摘要尚未实现）。
   */
  ClientBootstrapVO bootstrap(String authorization, String deviceId, Boolean full);
}
