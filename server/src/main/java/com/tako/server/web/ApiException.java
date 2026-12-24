package com.tako.server.web;

import java.util.Map;

/** 业务错误：code 用实施文档 §2.3 的固定错误码表。 */
public class ApiException extends RuntimeException {

  private final String code;
  private final int httpStatus;
  private final Map<String, Object> details;

  public ApiException(String code, int httpStatus, String message) {
    this(code, httpStatus, message, null);
  }

  public ApiException(String code, int httpStatus, String message, Map<String, Object> details) {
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
