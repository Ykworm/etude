package com.etude.server.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** 设置 / 调整部门额度请求。 */
public class DepartmentQuotaRequest {

  @NotNull(message = "月度令牌额度不能为空")
  @Min(value = 0, message = "月度令牌额度不能为负数")
  private Long tokenQuota;

  @NotBlank(message = "额度周期不能为空")
  @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$", message = "额度周期格式应为 YYYY-MM")
  private String period;

  private Integer version;

  public Long getTokenQuota() {
    return tokenQuota;
  }

  public void setTokenQuota(Long tokenQuota) {
    this.tokenQuota = tokenQuota;
  }

  public String getPeriod() {
    return period;
  }

  public void setPeriod(String period) {
    this.period = period;
  }

  public Integer getVersion() {
    return version;
  }

  public void setVersion(Integer version) {
    this.version = version;
  }
}
