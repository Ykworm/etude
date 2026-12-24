package com.etude.server.common;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;

/** 外部接口地址校验：仅允许公网 HTTPS 地址，拒绝回环、私网、链路本地地址以防 SSRF。 */
public final class EndpointValidator {

  private EndpointValidator() {}

  /** 校验供应商自定义接口地址。 */
  public static void requirePublicHttpsUrl(String baseUrl) {
    if (baseUrl == null || baseUrl.isBlank()) {
      throw Params.badRequest("baseUrl", "接口地址不能为空");
    }
    if (baseUrl.length() > BizConstants.PROVIDER_KEY_BASE_URL_MAX_LENGTH) {
      throw Params.badRequest("baseUrl", "接口地址不能超过 255 个字符");
    }
    URI uri;
    try {
      uri = URI.create(baseUrl);
    } catch (IllegalArgumentException e) {
      throw Params.badRequest("baseUrl", "接口地址不合法");
    }
    String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
    String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
    if (!"https".equals(scheme) || host.isBlank() || uri.getUserInfo() != null) {
      throw Params.badRequest("baseUrl", "接口地址只接受公网 https");
    }
    if (isForbiddenHost(host)) {
      throw Params.badRequest("baseUrl", "接口地址不允许指向内网或本机地址");
    }
  }

  /** 判断主机名或 IP 是否属于禁止访问的回环、私网或链路本地地址。 */
  static boolean isForbiddenHost(String host) {
    String normalized = host.endsWith(".") ? host.substring(0, host.length() - 1) : host;
    if ("localhost".equals(normalized)
        || normalized.endsWith(".localhost")
        || normalized.endsWith(".local")
        || "127.0.0.1".equals(normalized)
        || "::1".equals(normalized)
        || "0.0.0.0".equals(normalized)) {
      return true;
    }
    if (isPrivateIpv4Literal(normalized)) {
      return true;
    }
    // 尝试解析字面 IP 或本地 hosts 映射，防止 0177.0.0.1 / IPv6 映射等绕过
    try {
      for (InetAddress address : InetAddress.getAllByName(normalized)) {
        if (address.isAnyLocalAddress()
            || address.isLoopbackAddress()
            || address.isLinkLocalAddress()
            || address.isSiteLocalAddress()
            || address.isMulticastAddress()) {
          return true;
        }
      }
    } catch (UnknownHostException ignored) {
      // 非本机可解析域名时不做 DNS 阻断，由出站网关决定连通性
    }
    return false;
  }

  private static boolean isPrivateIpv4Literal(String host) {
    if (host.startsWith("10.") || host.startsWith("192.168.") || host.startsWith("169.254.") || host.startsWith("127.")) {
      return true;
    }
    if (host.startsWith("172.")) {
      String[] parts = host.split("\\.");
      if (parts.length > 1) {
        try {
          int second = Integer.parseInt(parts[1]);
          return second >= 16 && second <= 31;
        } catch (NumberFormatException ignored) {
          return false;
        }
      }
    }
    return false;
  }
}
