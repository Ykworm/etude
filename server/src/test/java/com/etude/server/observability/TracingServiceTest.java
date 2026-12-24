package com.etude.server.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TracingServiceTest {

  @Test
  void disabledWhenAppKeyMissing() {
    ApmProperties properties = new ApmProperties();
    TracingService service = new TracingService(properties);

    assertFalse(service.enabled());
    TraceCheckResult result = service.traceCheck();
    assertFalse(result.enabled());
    assertFalse(result.exported());
    assertNull(result.traceId());
    assertEquals("disabled", result.detail());

    Map<String, String> headers = new HashMap<>();
    service.inject(headers);
    assertTrue(headers.isEmpty());
    service.close();
  }

  @Test
  void endpointDefaultsToPlaintextGrpc() {
    ApmProperties properties = new ApmProperties();
    TracingService service = new TracingService(properties);
    assertTrue(service.endpoint().startsWith("http://"));
    assertEquals("apmplus-cn-beijing.volces.com:4317", service.endpoint().substring(7));
    service.close();
  }

  @Test
  void traceCheckExportsProbeSpan() {
    TraceFixture fixture = new TraceFixture();

    TraceCheckResult result = fixture.tracing.traceCheck();

    assertTrue(result.enabled());
    assertTrue(result.exported());
    assertNotNull(result.traceId());
    assertEquals(32, result.traceId().length());
    List<SpanData> spans = fixture.exporter.getFinishedSpanItems();
    assertEquals(1, spans.size());
    assertEquals("etude.trace_check", spans.get(0).getName());
    assertEquals(Boolean.TRUE, spans.get(0).getAttributes().get(TraceAttrs.ETUDE_PROBE));
    assertEquals(result.traceId(), spans.get(0).getTraceId());
  }

  @Test
  void traceCheckReportsExportFailureFromProbeExporter() {
    SpanExporter failingExporter =
        new SpanExporter() {
          @Override
          public CompletableResultCode export(Collection<SpanData> spans) {
            return CompletableResultCode.ofFailure();
          }

          @Override
          public CompletableResultCode flush() {
            return CompletableResultCode.ofSuccess();
          }

          @Override
          public CompletableResultCode shutdown() {
            return CompletableResultCode.ofSuccess();
          }
        };
    TracingService service =
        TracingService.forTesting(
            OpenTelemetry.noop(),
            SdkTracerProvider.builder().build(),
            failingExporter,
            CaptureMode.NO_CONTENT);

    TraceCheckResult result = service.traceCheck();

    assertTrue(result.enabled());
    assertFalse(result.exported());
    assertEquals("export_failed", result.detail());
  }

  @Test
  void captureModeFallsBackToNoContentOnInvalidValue() {
    assertEquals(CaptureMode.NO_CONTENT, CaptureMode.parse(null));
    assertEquals(CaptureMode.NO_CONTENT, CaptureMode.parse(""));
    assertEquals(CaptureMode.NO_CONTENT, CaptureMode.parse("bogus"));
    assertEquals(CaptureMode.SPAN_ONLY, CaptureMode.parse("span_only"));
    assertEquals(CaptureMode.NO_CONTENT, CaptureMode.parse("NO_CONTENT"));
    assertTrue(CaptureMode.SPAN_ONLY.capturesSpanContent());
    assertFalse(CaptureMode.NO_CONTENT.capturesSpanContent());
  }
}
