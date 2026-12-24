package com.etude.server.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.etude.server.common.RequestIdFilter;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.sdk.trace.data.SpanData;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;

class TraceFilterTest {

  private static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";
  private static final String PARENT_SPAN_ID = "00f067aa0ba902b7";
  private static final String TRACEPARENT = "00-" + TRACE_ID + "-" + PARENT_SPAN_ID + "-01";

  @Test
  void entrySpanCoversUnauthenticatedRequestAndExtractsTraceparent() throws Exception {
    TraceFixture fixture = new TraceFixture();
    TraceFilter filter = new TraceFilter(fixture.tracing);
    MockHttpServletRequest request =
        new MockHttpServletRequest("GET", "/api/tenants/E-1001/members");
    request.setScheme("http");
    request.setServerName("127.0.0.1");
    request.setServerPort(8090);
    request.addHeader("traceparent", TRACEPARENT);
    request.setAttribute(RequestIdFilter.REQUEST_ID_ATTRIBUTE, "req-1");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(
        request,
        response,
        (req, res) -> {
          ((MockHttpServletResponse) res).setStatus(401);
        });

    List<SpanData> spans = fixture.exporter.getFinishedSpanItems();
    assertEquals(1, spans.size());
    SpanData span = spans.get(0);
    assertEquals(TRACE_ID, span.getTraceId());
    assertEquals(PARENT_SPAN_ID, span.getParentSpanId());
    assertEquals("GET /api/tenants/E-1001/members", span.getName());
    assertEquals("GET", span.getAttributes().get(AttributeKey.stringKey("http.request.method")));
    assertEquals("GET", span.getAttributes().get(AttributeKey.stringKey("http.method")));
    assertEquals(
        401L, span.getAttributes().get(AttributeKey.longKey("http.response.status_code")));
    assertEquals(401L, span.getAttributes().get(AttributeKey.longKey("http.status_code")));
    assertEquals(
        "E-1001", span.getAttributes().get(AttributeKey.stringKey("etude.tenant_id")));
    assertEquals("req-1", span.getAttributes().get(AttributeKey.stringKey("etude.request_id")));
    assertEquals(TRACE_ID, response.getHeader("X-Trace-Id"));
  }

  @Test
  void routePatternRenamesSpanAndQueryIsNotInAttributes() throws Exception {
    TraceFixture fixture = new TraceFixture();
    TraceFilter filter = new TraceFilter(fixture.tracing);
    MockHttpServletRequest request =
        new MockHttpServletRequest("GET", "/api/tenants/E-1001/documents/DOC-1");
    request.setScheme("http");
    request.setServerName("127.0.0.1");
    request.setServerPort(8090);
    request.setQueryString("token=secret-value&page=1");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(
        request,
        response,
        (req, res) -> {
          ((MockHttpServletRequest) req)
              .setAttribute(
                  HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE,
                  "/api/tenants/{tenantId}/documents/{documentId}");
          ((MockHttpServletResponse) res).setStatus(200);
        });

    SpanData span = fixture.exporter.getFinishedSpanItems().get(0);
    assertEquals("GET /api/tenants/{tenantId}/documents/{documentId}", span.getName());
    assertEquals(
        "/api/tenants/{tenantId}/documents/{documentId}",
        span.getAttributes().get(AttributeKey.stringKey("http.route")));
    String httpUrl = span.getAttributes().get(AttributeKey.stringKey("http.url"));
    assertTrue(httpUrl.contains("/api/tenants/E-1001/documents/DOC-1"));
    assertTrue(!httpUrl.contains("token=secret-value"));
    assertTrue(!httpUrl.contains("?"));
  }

  @Test
  void disabledTracingPassesThroughWithoutHeaders() throws Exception {
    TracingService disabled = new TracingService(new ApmProperties());
    TraceFilter filter = new TraceFilter(disabled);
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/health");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(
        request,
        response,
        (req, res) -> ((MockHttpServletResponse) res).setStatus(200));

    assertNull(response.getHeader("X-Trace-Id"));
    assertEquals(200, response.getStatus());
  }
}
