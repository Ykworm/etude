package com.etude.server.service;

/** 把尚未落到网关的成员虚拟 Key 补齐，并回写本地 gateway_id。 */
public interface VirtualKeyEnsureService {

  /** 启动时给所有企业的正常成员补 Key。网关不可用时只记日志，不阻断启动。 */
  void ensureAllTenants();

  /** 给本企业正常成员补 Key。网关失败时抛业务异常。 */
  void ensureTenant(String tenantId);
}
