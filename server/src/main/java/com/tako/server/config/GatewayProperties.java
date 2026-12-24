package com.tako.server.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 模型网关（Bifrost）连接配置。管理凭据只存在服务端，不下发客户端、不写日志。 */
@Component
@ConfigurationProperties(prefix = "tako.gateway")
public class GatewayProperties {

  private String baseUrl = "http://127.0.0.1:8080";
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
