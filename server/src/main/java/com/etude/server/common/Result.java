package com.etude.server.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Map;

/**
 * 统一接口返回体。成功与失败都用同一套字段：code / message / data；失败时 details 可选。
 *
 * <p>成功时 {@code code} 固定为 {@code 0}。失败时 {@code code} 沿用实施文档第 2.3 节的业务错误码，
 * HTTP 状态码仍按该表返回，方便网关与浏览器按状态分流。
 */
public class Result<T> {

  public static final String SUCCESS_CODE = "0";
  public static final String SUCCESS_MESSAGE = "ok";

  private String code;
  private String message;
  private T data;

  @JsonInclude(JsonInclude.Include.NON_EMPTY)
  private Map<String, Object> details;

  public Result() {}

  public Result(String code, String message, T data, Map<String, Object> details) {
    this.code = code;
    this.message = message;
    this.data = data;
    this.details = details;
  }

  /** 构造带业务数据的成功返回体。 */
  public static <T> Result<T> ok(T data) {
    return new Result<>(SUCCESS_CODE, SUCCESS_MESSAGE, data, null);
  }

  /** 构造无业务数据的成功返回体。 */
  public static Result<Void> ok() {
    return ok(null);
  }

  /** 构造不带 details 的失败返回体。 */
  public static <T> Result<T> fail(String code, String message) {
    return fail(code, message, null);
  }

  /** 构造失败返回体；details 为空时自动省略。 */
  public static <T> Result<T> fail(String code, String message, Map<String, Object> details) {
    Map<String, Object> safeDetails = details == null || details.isEmpty() ? null : details;
    return new Result<>(code, message, null, safeDetails);
  }

  public String getCode() {
    return code;
  }

  public void setCode(String code) {
    this.code = code;
  }

  public String getMessage() {
    return message;
  }

  public void setMessage(String message) {
    this.message = message;
  }

  public T getData() {
    return data;
  }

  public void setData(T data) {
    this.data = data;
  }

  public Map<String, Object> getDetails() {
    return details;
  }

  public void setDetails(Map<String, Object> details) {
    this.details = details;
  }
}
