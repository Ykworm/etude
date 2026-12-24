package com.etude.server.observability;

import java.util.Locale;

/** OTel GenAI 规范定义的内容捕获开关；未配置或非法值一律回退 NO_CONTENT。 */
public enum CaptureMode {
  NO_CONTENT,
  SPAN_ONLY,
  SPAN_AND_EVENT,
  EVENT_ONLY;

  /** 解析配置值；非法值回退 NO_CONTENT（默认最安全）。 */
  public static CaptureMode parse(String value) {
    if (value == null || value.isBlank()) {
      return NO_CONTENT;
    }
    try {
      return CaptureMode.valueOf(value.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      return NO_CONTENT;
    }
  }

  /** 是否允许把内容写进 span 属性。 */
  public boolean capturesSpanContent() {
    return this == SPAN_ONLY || this == SPAN_AND_EVENT;
  }

  /** 是否允许把内容写进 span event。 */
  public boolean capturesEventContent() {
    return this == EVENT_ONLY || this == SPAN_AND_EVENT;
  }
}
