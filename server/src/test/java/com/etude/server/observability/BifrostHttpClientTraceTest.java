package com.etude.server.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import com.etude.server.config.GatewayProperties;
import com.etude.server.service.impl.gateway.BifrostHttpClient;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.context.Scope;
import io.opentelemetry.sdk.trace.data.SpanData;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class BifrostHttpClientTraceTest {

  @Test
  void outboundCarriesTraceparentAndClientSpanSkipsQuery() throws Exception {
    AtomicReference<String> receivedTraceparent = new AtomicReference<>();
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/api/ping",
        exchange -> {
          receivedTraceparent.set(exchange.getRequestHeaders().getFirst("traceparent"));
          byte[] body = "{\"ok\":true}".getBytes();
          exchange.getResponseHeaders().set("Content-Type", "application/json");
          exchange.sendResponseHeaders(200, body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
    server.start();
    try {
      GatewayProperties properties = new GatewayProperties();
      properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
      TraceFixture fixture = new TraceFixture();
      BifrostHttpClient client =
          new BifrostHttpClient(properties, new ObjectMapper(), fixture.tracing);

      Span parent = fixture.tracing.tracer().spanBuilder("parent").startSpan();
      try (Scope ignored = parent.makeCurrent()) {
        client.send("GET", "/api/ping?key=secret-query", null);
      } finally {
        parent.end();
      }

      String traceparent = receivedTraceparent.get();
      assertNotNull(traceparent);
      assertTrue(traceparent.startsWith("00-" + parent.getSpanContext().getTraceId() + "-"));
      assertTrue(traceparent.endsWith("-01"));
      assertFalse(traceparent.contains("secret-query"));

      SpanData clientSpan = null;
      for (SpanData span : fixture.exporter.getFinishedSpanItems()) {
        if ("HTTP GET /api/ping".equals(span.getName())) {
          clientSpan = span;
        }
      }
      assertNotNull(clientSpan);
      assertEquals(parent.getSpanContext().getTraceId(), clientSpan.getTraceId());
      assertEquals(
          parent.getSpanContext().getSpanId(), clientSpan.getParentSpanId());
      assertEquals(
          "GET",
          clientSpan.getAttributes().get(io.opentelemetry.api.common.AttributeKey.stringKey("http.request.method")));
      assertEquals(
          200L,
          clientSpan
              .getAttributes()
              .get(io.opentelemetry.api.common.AttributeKey.longKey("http.response.status_code")));
      String httpUrl =
          clientSpan.getAttributes().get(io.opentelemetry.api.common.AttributeKey.stringKey("http.url"));
      assertTrue(httpUrl.endsWith("/api/ping"));
      assertFalse(httpUrl.contains("secret-query"));
    } finally {
      server.stop(0);
    }
  }
}
