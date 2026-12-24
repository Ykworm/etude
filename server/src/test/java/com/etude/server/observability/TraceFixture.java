package com.etude.server.observability;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.context.propagation.ContextPropagators;
import io.opentelemetry.context.propagation.TextMapPropagator;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.resources.Resource;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;

/** 测试用装配：内存 exporter，不触碰外网。 */
final class TraceFixture {

  final InMemorySpanExporter exporter = InMemorySpanExporter.create();
  final SdkTracerProvider provider;
  final TracingService tracing;

  TraceFixture() {
    this(CaptureMode.NO_CONTENT);
  }

  TraceFixture(CaptureMode mode) {
    provider =
        SdkTracerProvider.builder()
            .setResource(
                Resource.create(Attributes.of(TraceAttrs.SERVICE_NAME, "etude-server-test")))
            .addSpanProcessor(SimpleSpanProcessor.create(exporter))
            .build();
    OpenTelemetry openTelemetry =
        OpenTelemetrySdk.builder()
            .setTracerProvider(provider)
            .setPropagators(
                ContextPropagators.create(
                    TextMapPropagator.composite(
                        io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator
                            .getInstance())))
            .build();
    tracing = TracingService.forTesting(openTelemetry, provider, exporter, mode);
  }
}
