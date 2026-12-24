package com.etude.server.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

/** 添加供应商密钥。{@code value} 只在本次请求里出现，不落库、不回显。 */
public class ProviderKeyCreateRequest {

  @NotBlank(message = "供应商不能为空")
  private String provider;

  @NotBlank(message = "密钥名称不能为空")
  @Size(max = 64, message = "密钥名称不能超过 64 个字符")
  private String name;

  @NotBlank(message = "API Key 不能为空")
  @Size(min = 8, max = 512, message = "API Key 长度需要 8～512 个字符")
  private String value;

  @Size(max = 255, message = "接口地址不能超过 255 个字符")
  private String baseUrl;

  private List<String> models;

  private Boolean enabled;

  public String getProvider() {
    return provider;
  }

  public void setProvider(String provider) {
    this.provider = provider;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getValue() {
    return value;
  }

  public void setValue(String value) {
    this.value = value;
  }

  public String getBaseUrl() {
    return baseUrl;
  }

  public void setBaseUrl(String baseUrl) {
    this.baseUrl = baseUrl;
  }

  public List<String> getModels() {
    return models;
  }

  public void setModels(List<String> models) {
    this.models = models;
  }

  public Boolean getEnabled() {
    return enabled;
  }

  public void setEnabled(Boolean enabled) {
    this.enabled = enabled;
  }
}
