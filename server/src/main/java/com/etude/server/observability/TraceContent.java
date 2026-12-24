package com.etude.server.observability;

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.Span;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * span 内容捕获的出口前脱敏与截断。
 *
 * <p>默认 NO_CONTENT；只有显式打开内容开关时才写内容，且先做敏感信息黑名单替换再写 span
 * 属性。单个文本 part 上限 8 KiB、属性序列化后 64 KiB（这里按 part 8 KiB 截断并记录
 * {@code etude.content.truncated=true}）。
 */
public final class TraceContent {

  public static final int MAX_PART_BYTES = 8 * 1024;
  public static final int MAX_ATTRIBUTE_BYTES = 64 * 1024;

  private static final Pattern HEADER_PAIR =
      Pattern.compile(
          "(?i)(authorization|cookie|set-cookie|x-byteapm-appkey|x-bifrost-setup-token"
              + "|bifrost_setup_token|etude_virtual_key|virtual[_-]?key"
              + "|access[_-]?token|refresh[_-]?token|id[_-]?token|\\btoken\\b|password|passwd|secret)"
              + "\\s*[:=]\\s*[^\\s,;]+");
  private static final Pattern BEARER = Pattern.compile("(?i)\\bBearer\\s+[A-Za-z0-9._~+/=-]+");
  private static final Pattern JSON_SECRET =
      Pattern.compile(
          "(?i)(\"(?:token|access_token|refresh_token|password|secret|api_key)\"\\s*:\\s*\")[^\"]*");
  private static final Pattern SK_KEY = Pattern.compile("\\bsk-[A-Za-z0-9_-]{8,}");
  private static final Pattern BF_KEY = Pattern.compile("\\bbf-[A-Za-z0-9_-]{8,}");

  private TraceContent() {}

  /** 出口前脱敏：把凭据/令牌/敏感 Header 替换为 [REDACTED]。 */
  public static String sanitize(String text) {
    if (text == null || text.isEmpty()) {
      return text;
    }
    String result = BEARER.matcher(text).replaceAll("Bearer [REDACTED]");
    result = HEADER_PAIR.matcher(result).replaceAll("$1=[REDACTED]");
    result = JSON_SECRET.matcher(result).replaceAll("$1[REDACTED]");
    result = SK_KEY.matcher(result).replaceAll("sk-[REDACTED]");
    result = BF_KEY.matcher(result).replaceAll("bf-[REDACTED]");
    return result;
  }

  /** 按 UTF-8 字节数截断，避免把多字节字符截成半个。 */
  public static String truncateBytes(String text, int maxBytes) {
    if (text == null || maxBytes <= 0) {
      return text == null ? null : "";
    }
    if (text.length() * 3 <= maxBytes) {
      // 最坏情况（每字符 3 字节）也未超限，直接返回
      return text;
    }
    StringBuilder out = new StringBuilder();
    int bytes = 0;
    for (int i = 0; i < text.length(); ) {
      int codePoint = text.codePointAt(i);
      int charCount = Character.charCount(codePoint);
      int codePointBytes = new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8).length;
      if (bytes + codePointBytes > maxBytes) {
        break;
      }
      out.appendCodePoint(codePoint);
      bytes += codePointBytes;
      i += charCount;
    }
    return out.toString();
  }

  /**
   * 按内容开关写入文本属性：关闭时不写；打开时先脱敏再按 8 KiB 截断，截断则标记
   * {@code etude.content.truncated=true}。
   */
  public static void put(Span span, AttributeKey<String> key, String value, CaptureMode mode) {
    if (span == null || key == null || value == null || mode == null || !mode.capturesSpanContent()) {
      return;
    }
    String sanitized = sanitize(value);
    String truncated = truncateBytes(sanitized, MAX_PART_BYTES);
    boolean wasTruncated = truncated.length() < sanitized.length();
    String serialized = truncated;
    if (serialized.getBytes(StandardCharsets.UTF_8).length > MAX_ATTRIBUTE_BYTES) {
      serialized = truncateBytes(serialized, MAX_ATTRIBUTE_BYTES);
      wasTruncated = true;
    }
    span.setAttribute(key, serialized);
    if (wasTruncated) {
      span.setAttribute(TraceAttrs.ETUDE_CONTENT_TRUNCATED, true);
    }
  }
}
