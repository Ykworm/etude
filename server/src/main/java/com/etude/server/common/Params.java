package com.etude.server.common;

import java.util.Map;

/** 请求参数与分页边界校验工具，避免在各 Service 重复实现。 */
public final class Params {

  private Params() {}

  /** 去除首尾空白，空串返回 null。 */
  public static String trimToNull(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  /** 若为 null 或纯空白则返回 null，否则保留原值。 */
  public static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }

  /** 解析并校验页码（默认 1）。 */
  public static int pageOf(Integer page) {
    return pageOf(page, "page");
  }

  /** 解析并校验页码，非法时携带指定字段名报错。 */
  public static int pageOf(Integer page, String field) {
    if (page == null) {
      return BizConstants.DEFAULT_PAGE;
    }
    if (page < 1) {
      throw badRequest(field, field + " 必须大于 0");
    }
    return page;
  }

  /** 解析并校验每页条数。 */
  public static int pageSizeOf(Integer pageSize, int defaultSize) {
    return pageSizeOf(pageSize, defaultSize, "pageSize");
  }

  /** 解析并校验每页条数，非法时携带指定字段名报错。 */
  public static int pageSizeOf(Integer pageSize, int defaultSize, String field) {
    if (pageSize == null) {
      return defaultSize;
    }
    if (pageSize < 1 || pageSize > BizConstants.MAX_PAGE_SIZE) {
      throw badRequest(field, field + " 超出范围");
    }
    return pageSize;
  }

  /** 构造 40001 字段校验异常。 */
  public static BusinessException badRequest(String field, String message) {
    return new BusinessException(ErrorCodes.BAD_REQUEST, 400, message, Map.of("field", field));
  }
}
