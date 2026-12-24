package com.etude.server.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** 编辑供应商密钥。{@code value} 留空表示不更换。 */
public class ProviderKeyUpdateRequest {

  private String provider;

  @Size(max = 64, message = "密钥名称不能超过 64 个字符")
  private String name;

  @Size(max = 512, message = "API Key 不能超过 512 个字符")
  private String value;

  @Size(max = 255, message = "接口地址不能超过 255 个字符")
  private String baseUrl;

  private List<String> models;

  private Boolean enabled;

  @NotNull(message = "version 不能为空")
  private Integer version;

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

  public Integer getVersion() {
    return version;
  }

  public void setVersion(Integer version) {
    this.version = version;
  }
}
