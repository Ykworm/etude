package com.etude.server.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 按已填的供应商和 Key 读取可用模型。编辑时可不传 {@code value}，改用已保存的密钥。 */
public class ProviderKeyDiscoverRequest {

  @NotBlank(message = "供应商不能为空")
  private String provider;

  @Size(max = 512, message = "API Key 不能超过 512 个字符")
  private String value;

  @Size(max = 255, message = "接口地址不能超过 255 个字符")
  private String baseUrl;

  private String keyId;

  public String getProvider() {
    return provider;
  }

  public void setProvider(String provider) {
    this.provider = provider;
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

  public String getKeyId() {
    return keyId;
  }

  public void setKeyId(String keyId) {
    this.keyId = keyId;
  }
}
