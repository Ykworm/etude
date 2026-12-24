package com.etude.server.service;

/** 网关返回 404：资源在网关侧不存在（如虚拟 Key 已被删）。调用方可按幂等处理。 */
public class GatewayNotFoundException extends RuntimeException {

  public GatewayNotFoundException() {
    super("gateway resource not found");
  }
}
