package com.etude.server.common;

/** 业务错误码，与实施文档第 2.3 节固定表一致。 */
public final class ErrorCodes {

  private ErrorCodes() {}

  public static final String BAD_REQUEST = "40001";
  public static final String FILE_TOO_LARGE = "40002";
  public static final String FILE_TYPE_UNSUPPORTED = "40003";
  public static final String FILE_EMPTY = "40004";
  public static final String UNAUTHORIZED = "40101";
  public static final String TOKEN_EXPIRED = "40102";
  public static final String FORBIDDEN = "40301";
  public static final String ROLE_DENIED = "40302";
  public static final String STATUS_DENIED = "40303";
  public static final String NOT_FOUND = "40401";
  public static final String TENANT_MISMATCH = "40402";
  public static final String CONFLICT = "40901";
  public static final String VERSION_CONFLICT = "40902";
  public static final String VALIDATION_FAILED = "42201";
  public static final String QUOTA_EXCEEDED = "42202";
  public static final String QUOTA_BELOW_USAGE = "42203";
  public static final String TARGET_STATUS_INVALID = "42205";
  public static final String LIST_INVALID = "42206";
  public static final String GATEWAY_FAILED = "50201";
  public static final String GATEWAY_MISMATCH = "50202";
  public static final String DEPENDENCY_UNAVAILABLE = "50301";
  public static final String INTERNAL = "50000";
}
