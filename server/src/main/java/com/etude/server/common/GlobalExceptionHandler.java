package com.etude.server.common;

import cn.dev33.satoken.exception.NotLoginException;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** 把异常统一收成 {@link Result}，避免各接口各自拼错误体。 */
@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  /** 处理业务异常，按异常自带的 HTTP 状态码与业务错误码返回。 */
  @ExceptionHandler(BusinessException.class)
  public ResponseEntity<Result<Void>> handleBusiness(BusinessException e) {
    return ResponseEntity.status(e.getHttpStatus())
        .body(Result.fail(e.getCode(), e.getMessage(), e.getDetails()));
  }

  /** 网关 404 没被业务层转成幂等结果时，对外仍按网关调用失败返回，不要漏成 500。 */
  @ExceptionHandler(com.etude.server.service.GatewayNotFoundException.class)
  public ResponseEntity<Result<Void>> handleGatewayNotFound(
      com.etude.server.service.GatewayNotFoundException e) {
    return ResponseEntity.status(502).body(Result.fail(ErrorCodes.GATEWAY_FAILED, "模型网关调用失败"));
  }

  /** 处理 Sa-Token 未登录异常，返回 40101。 */
  @ExceptionHandler(NotLoginException.class)
  public ResponseEntity<Result<Void>> handleNotLogin(NotLoginException e) {
    return ResponseEntity.status(401)
        .body(Result.fail(ErrorCodes.UNAUTHORIZED, "未登录或令牌失效"));
  }

  /** 处理 Bean Validation 参数校验失败，附带出错字段名。 */
  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<Result<Void>> handleValid(MethodArgumentNotValidException e) {
    FieldError fieldError = e.getBindingResult().getFieldError();
    String field = fieldError == null ? null : fieldError.getField();
    String message = fieldError == null ? "参数不合法" : fieldError.getDefaultMessage();
    Map<String, Object> details = field == null ? null : Map.of("field", field);
    return ResponseEntity.status(400).body(Result.fail(ErrorCodes.BAD_REQUEST, message, details));
  }

  /** 访问了不存在的路径（网站是纯接口服务，没有静态页面）：按 404 返回，不要算成 500。 */
  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<Result<Void>> handleNoResource(NoResourceFoundException e) {
    return ResponseEntity.status(404).body(Result.fail(ErrorCodes.NOT_FOUND, "接口不存在"));
  }

  /** multipart 超过 spring.servlet.multipart.max-file-size（6MB）时在进控制器之前就抛出来。 */
  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<Result<Void>> handleUploadTooLarge(MaxUploadSizeExceededException e) {
    return ResponseEntity.status(413)
        .body(
            Result.fail(
                ErrorCodes.FILE_TOO_LARGE,
                "图片不能超过 5MB",
                Map.of("maxMb", BizConstants.MAX_IMAGE_MB)));
  }

  /** 兜底处理未捕获异常，记录错误日志并对调用方屏蔽内部细节。 */
  @ExceptionHandler(Exception.class)
  public ResponseEntity<Result<Void>> handleOther(Exception e) {
    log.error("unhandled error", e);
    return ResponseEntity.status(500).body(Result.fail(ErrorCodes.INTERNAL, "服务内部错误"));
  }
}
