package com.etude.server.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 模型网关（Bifrost）连接配置。管理凭据只存在服务端，不下发客户端、不写日志。 */
@Component
@ConfigurationProperties(prefix = "etude.gateway")
public class GatewayProperties {

  private String baseUrl = "http://127.0.0.1:8080";
  /** 下发给客户端的推理入口根地址；空则回退 {@link #baseUrl}。 */
  private String publicUrl = "";
  private String apiKey = "";
  private String setupToken = "";
  private String adminUser = "";
  private String adminPassword = "";
  private int connectTimeoutMs = 2000;
  private int readTimeoutMs = 5000;

  public String getBaseUrl() {
    return baseUrl;
  }

  public void setBaseUrl(String baseUrl) {
    this.baseUrl = baseUrl;
  }

  public String getPublicUrl() {
    return publicUrl;
  }

  public void setPublicUrl(String publicUrl) {
    this.publicUrl = publicUrl;
  }

  /** 客户端推理入口：优先 publicUrl，否则用管理接口同一根地址。 */
  public String resolvePublicUrl() {
    if (publicUrl != null && !publicUrl.isBlank()) {
      return trimTrailingSlash(publicUrl);
    }
    return trimTrailingSlash(baseUrl == null ? "" : baseUrl);
  }

  private static String trimTrailingSlash(String value) {
    String url = value.trim();
    while (url.endsWith("/")) {
      url = url.substring(0, url.length() - 1);
    }
    return url;
  }

  public String getApiKey() {
    return apiKey;
  }

  public void setApiKey(String apiKey) {
    this.apiKey = apiKey;
  }

  public String getSetupToken() {
    return setupToken;
  }

  public void setSetupToken(String setupToken) {
    this.setupToken = setupToken;
  }

  public String getAdminUser() {
    return adminUser;
  }

  public void setAdminUser(String adminUser) {
    this.adminUser = adminUser;
  }

  public String getAdminPassword() {
    return adminPassword;
  }

  public void setAdminPassword(String adminPassword) {
    this.adminPassword = adminPassword;
  }

  public int getConnectTimeoutMs() {
    return connectTimeoutMs;
  }

  public void setConnectTimeoutMs(int connectTimeoutMs) {
    this.connectTimeoutMs = connectTimeoutMs;
  }

  public int getReadTimeoutMs() {
    return readTimeoutMs;
  }

  public void setReadTimeoutMs(int readTimeoutMs) {
    this.readTimeoutMs = readTimeoutMs;
  }
}
