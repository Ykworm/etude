package com.etude.server.common;

import java.util.Map;

/** 业务异常：由全局异常处理转成统一 {@link Result}。 */
public class BusinessException extends RuntimeException {

  private final String code;
  private final int httpStatus;
  private final Map<String, Object> details;

  public BusinessException(String code, int httpStatus, String message) {
    this(code, httpStatus, message, null);
  }

  public BusinessException(String code, int httpStatus, String message, Map<String, Object> details) {
    super(message);
    this.code = code;
    this.httpStatus = httpStatus;
    this.details = details;
  }

  public String getCode() {
    return code;
  }

  public int getHttpStatus() {
    return httpStatus;
  }

  public Map<String, Object> getDetails() {
    return details;
  }
}
