package com.etude.server.observability;

import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import java.util.Collection;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 包装真实 exporter：导出失败只记一条告警日志（不打印 span 内容、请求头或 AppKey），
 * 业务请求不受影响；同时避免 OTel 内部 JUL 日志级别过低导致失败不可见。
 */
final class LoggingSpanExporter implements SpanExporter {

  private static final Logger log = LoggerFactory.getLogger(LoggingSpanExporter.class);

  private final SpanExporter delegate;

  LoggingSpanExporter(SpanExporter delegate) {
    this.delegate = delegate;
  }

  @Override
  public CompletableResultCode export(Collection<SpanData> spans) {
    try {
      CompletableResultCode result = delegate.export(spans);
      result.whenComplete(
          () -> {
            if (!result.isSuccess()) {
              log.warn("trace: export failed ({} spans)", spans.size());
            }
          });
      return result;
    } catch (RuntimeException e) {
      log.warn("trace: export failed ({} spans, {})", spans.size(), e.getClass().getSimpleName());
      return CompletableResultCode.ofFailure();
    }
  }

  @Override
  public CompletableResultCode flush() {
    return delegate.flush();
  }

  @Override
  public CompletableResultCode shutdown() {
    return delegate.shutdown();
  }
}
