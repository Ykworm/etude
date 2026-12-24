package com.tako.server.web;

import cn.dev33.satoken.exception.NotLoginException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  private static Map<String, Object> error(String code, String message, Map<String, Object> details) {
    Map<String, Object> err = new LinkedHashMap<>();
    err.put("code", code);
    err.put("message", message);
    if (details != null && !details.isEmpty()) {
      err.put("details", details);
    }
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("error", err);
    return body;
  }

  @ExceptionHandler(ApiException.class)
  public ResponseEntity<Map<String, Object>> handleApi(ApiException e) {
    return ResponseEntity.status(e.getHttpStatus())
        .body(error(e.getCode(), e.getMessage(), e.getDetails()));
  }

  @ExceptionHandler(NotLoginException.class)
  public ResponseEntity<Map<String, Object>> handleNotLogin(NotLoginException e) {
    return ResponseEntity.status(401).body(error("40101", "未登录或令牌失效", null));
  }

  /** 访问了不存在的路径（网站是纯接口服务，没有静态页面）：按 404 返回，不要算成 500。 */
  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<Map<String, Object>> handleNoResource(NoResourceFoundException e) {
    return ResponseEntity.status(404).body(error("40401", "接口不存在", null));
  }

  /** multipart 超过 spring.servlet.multipart.max-file-size（6MB）时在进控制器之前就抛出来。 */
  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<Map<String, Object>> handleUploadTooLarge(MaxUploadSizeExceededException e) {
    return ResponseEntity.status(413).body(error("40002", "图片不能超过 5MB", Map.of("maxMb", 5)));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<Map<String, Object>> handleOther(Exception e) {
    log.error("unhandled error", e);
    return ResponseEntity.status(500).body(error("50000", "服务内部错误", null));
  }
}
