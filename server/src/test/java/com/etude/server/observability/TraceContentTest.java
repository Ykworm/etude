package com.etude.server.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.sdk.trace.data.SpanData;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class TraceContentTest {

  @Test
  void sanitizeRedactsCredentialsAndHeaders() {
    String raw =
        "Authorization: Bearer abc.def.ghi\n"
            + "Cookie: sid=secret-cookie; theme=dark\n"
            + "content={\"token\":\"tok-123\",\"password\":\"p@ss\"}\n"
            + "key sk-abcdefgh12345678 and bf-E1001-M1004-abcdefgh\n"
            + "X-ByteAPM-AppKey=app-key-value\n"
            + "BIFROST_SETUP_TOKEN=setup-token-value";

    String sanitized = TraceContent.sanitize(raw);

    assertFalse(sanitized.contains("abc.def.ghi"));
    assertFalse(sanitized.contains("secret-cookie"));
    assertFalse(sanitized.contains("tok-123"));
    assertFalse(sanitized.contains("p@ss"));
    assertFalse(sanitized.contains("sk-abcdefgh12345678"));
    assertFalse(sanitized.contains("bf-E1001-M1004-abcdefgh"));
    assertFalse(sanitized.contains("app-key-value"));
    assertFalse(sanitized.contains("setup-token-value"));
    assertTrue(sanitized.contains("[REDACTED]"));
  }

  @Test
  void truncateBytesKeepsUtf8BoundaryAndLimit() {
    String text = "中".repeat(4000); // 12000 bytes > 8 KiB

    String truncated = TraceContent.truncateBytes(text, TraceContent.MAX_PART_BYTES);

    int bytes = truncated.getBytes(StandardCharsets.UTF_8).length;
    assertTrue(bytes <= TraceContent.MAX_PART_BYTES);
    assertTrue(truncated.length() > 0);
    assertFalse(truncated.contains("\uFFFD"));
    assertEquals("中".repeat(2730), truncated);
  }

  @Test
  void putIsNoopWhenContentCaptureDisabled() {
    TraceFixture fixture = new TraceFixture(CaptureMode.NO_CONTENT);
    Span span = fixture.tracing.tracer().spanBuilder("test").startSpan();
    TraceContent.put(span, TraceAttrs.GEN_AI_INPUT_MESSAGES, "hello", fixture.tracing.captureMode());
    span.end();

    SpanData data = onlySpan(fixture);
    assertNull(data.getAttributes().get(TraceAttrs.GEN_AI_INPUT_MESSAGES));
  }

  @Test
  void putSanitizesAndMarksTruncationWhenContentCaptureEnabled() {
    TraceFixture fixture = new TraceFixture(CaptureMode.SPAN_ONLY);
    Span span = fixture.tracing.tracer().spanBuilder("test").startSpan();
    String raw = "Authorization: Bearer secret-token " + "x".repeat(9000);
    TraceContent.put(span, TraceAttrs.GEN_AI_INPUT_MESSAGES, raw, fixture.tracing.captureMode());
    span.end();

    SpanData data = onlySpan(fixture);
    String stored = data.getAttributes().get(TraceAttrs.GEN_AI_INPUT_MESSAGES);
    assertNotNull(stored);
    assertFalse(stored.contains("secret-token"));
    assertTrue(stored.getBytes(StandardCharsets.UTF_8).length <= TraceContent.MAX_PART_BYTES);
    assertEquals(Boolean.TRUE, data.getAttributes().get(TraceAttrs.ETUDE_CONTENT_TRUNCATED));
  }

  private static SpanData onlySpan(TraceFixture fixture) {
    List<SpanData> spans = fixture.exporter.getFinishedSpanItems();
    assertEquals(1, spans.size());
    return spans.get(0);
  }
}
