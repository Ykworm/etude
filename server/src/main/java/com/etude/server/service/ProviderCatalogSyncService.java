package com.etude.server.service;

/** 按网站供应商目录，确保网关上已有对应供应商和固定接口地址。 */
public interface ProviderCatalogSyncService {

  /** 启动时对齐整份目录。单个供应商失败只记日志，不阻断网站启动。 */
  void ensureAll();

  /** 添加密钥前对齐一个供应商。失败抛业务异常，避免 Key 打到错误地址。 */
  void ensure(String provider);
}
