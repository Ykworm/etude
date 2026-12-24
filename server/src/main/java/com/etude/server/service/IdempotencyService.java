package com.etude.server.service;

import java.util.function.Supplier;

/** 创建类 / 动作类接口的幂等键支持：24 小时内同键返回同一结果（单进程内存）。 */
public interface IdempotencyService {

  /** 在指定作用域下按幂等键执行动作；24 小时内重复请求直接返回缓存结果。 */
  <T> T execute(String scope, String key, Supplier<T> action);
}
