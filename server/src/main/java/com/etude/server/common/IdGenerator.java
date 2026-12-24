package com.etude.server.common;

import java.util.UUID;

/** 业务主键生成工具（前缀 + 12 位随机十六进制）。 */
public final class IdGenerator {

  private IdGenerator() {}

  /** 生成带指定前缀的业务唯一编号。 */
  public static String nextId(String prefix) {
    return prefix
        + UUID.randomUUID()
            .toString()
            .replace("-", "")
            .substring(0, BizConstants.GENERATED_ID_LENGTH);
  }
}
