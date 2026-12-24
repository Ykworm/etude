package com.etude.server.observability;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.propagation.ContextPropagators;
import io.opentelemetry.context.propagation.TextMapGetter;
import io.opentelemetry.context.propagation.TextMapPropagator;
import io.opentelemetry.context.propagation.TextMapSetter;
import io.opentelemetry.exporter.otlp.trace.OtlpGrpcSpanExporter;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.resources.Resource;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.BatchSpanProcessor;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import io.opentelemetry.sdk.trace.samplers.Sampler;
import io.opentelemetry.sdk.common.CompletableResultCode;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 火山引擎 APMPlus 接入装配。
 *
 * <p>采用程序化 OpenTelemetry Java SDK（而不是 Java Agent）：项目本地凭据通过
 * {@code spring.config.import} 从仓库根目录的 {@code .env} 读取，Java Agent 只看 OS 环境变量，看不见
 * 这份配置；程序化装配直接读 Spring Environment，本地/测试无 Key 时整体 noop，不建 exporter、不发网络请求。
 *
 * <p>OTLP/gRPC 明文上报到 4317，鉴权只带请求头 {@code X-ByteAPM-AppKey}；AppKey 不写日志、不进 span 属性。
 */
@Component
public class TracingService implements AutoCloseable {

  private static final Logger log = LoggerFactory.getLogger(TracingService.class);
  private static final String APM_KEY_HEADER = "X-ByteAPM-AppKey";
  private static final String DEFAULT_ENDPOINT = "apmplus-cn-beijing.volces.com:4317";

  private static final TextMapGetter<HttpServletRequest> REQUEST_GETTER =
      new TextMapGetter<>() {
        @Override
        public Iterable<String> keys(HttpServletRequest carrier) {
          List<String> keys = new ArrayList<>();
          if (carrier == null) {
            return keys;
          }
          Enumeration<String> names = carrier.getHeaderNames();
          if (names != null) {
            while (names.hasMoreElements()) {
              keys.add(names.nextElement());
            }
          }
          return keys;
        }

        @Override
        public String get(HttpServletRequest carrier, String key) {
          return carrier == null || key == null ? null : carrier.getHeader(key);
        }
      };

  private static final TextMapSetter<Map<String, String>> MAP_SETTER =
      (carrier, key, value) -> {
        if (carrier != null && key != null && value != null) {
          carrier.put(key, value);
        }
      };

  private final OpenTelemetry openTelemetry;
  private final SdkTracerProvider tracerProvider;
  /** 探针直连的真实 exporter（不走批量队列，确保 exported 反映本次探针 span 的结果）。 */
  private final SpanExporter probeExporter;
  private final Resource resource;
  private final Tracer tracer;
  private final boolean enabled;
  private final CaptureMode captureMode;
  private final String serviceName;
  private final String endpoint;
  private final AtomicBoolean closed = new AtomicBoolean(false);

  @Autowired
  public TracingService(ApmProperties properties) {
    this(build(properties));
  }

  private TracingService(BuildResult state) {
    this.openTelemetry = state.openTelemetry;
    this.tracerProvider = state.tracerProvider;
    this.probeExporter = state.probeExporter;
    this.resource = state.resource;
    this.tracer = state.openTelemetry.getTracer(TraceAttrs.INSTRUMENTATION_SCOPE);
    this.enabled = state.enabled;
    this.captureMode = state.captureMode;
    this.serviceName = state.serviceName;
    this.endpoint = state.endpoint;
  }

  /** 单测入口：使用内存 exporter 提供的 OpenTelemetry，不触碰外网。 */
  static TracingService forTesting(
      OpenTelemetry openTelemetry,
      SdkTracerProvider tracerProvider,
      SpanExporter probeExporter,
      CaptureMode captureMode) {
    return new TracingService(
        new BuildResult(
            openTelemetry,
            tracerProvider,
            probeExporter,
            Resource.create(Attributes.of(TraceAttrs.SERVICE_NAME, "etude-server-test")),
            true,
            captureMode,
            "etude-server",
            "test"));
  }

  private record BuildResult(
      OpenTelemetry openTelemetry,
      SdkTracerProvider tracerProvider,
      SpanExporter probeExporter,
      Resource resource,
      boolean enabled,
      CaptureMode captureMode,
      String serviceName,
      String endpoint) {}

  private static BuildResult build(ApmProperties properties) {
    String appKey = properties.getAppKey() == null ? "" : properties.getAppKey().trim();
    CaptureMode mode = CaptureMode.parse(properties.getCaptureContent());
    String endpoint = normalizeEndpoint(properties.getEndpoint());
    String serviceName =
        properties.getServiceName() == null || properties.getServiceName().isBlank()
            ? "etude-server"
            : properties.getServiceName().trim();

    if (mode != CaptureMode.NO_CONTENT) {
      log.warn(
          "trace: content capture enabled mode={}（请确认出口前脱敏生效，默认应为 NO_CONTENT）", mode);
    }

    if (appKey.isEmpty()) {
      OpenTelemetry noop = OpenTelemetry.noop();
      log.info("trace: disabled (ETUDE_APMPLUS_APP_KEY 未配置)");
      return new BuildResult(noop, null, null, null, false, mode, serviceName, endpoint);
    }

    Resource resource =
        Resource.getDefault()
            .merge(
                Resource.create(
                    Attributes.of(
                        TraceAttrs.SERVICE_NAME,
                        serviceName,
                        TraceAttrs.SERVICE_INSTANCE_ID,
                        instanceId(),
                        TraceAttrs.APMPLUS_BUSINESS_TYPE,
                        TraceAttrs.APMPLUS_BUSINESS_TYPE_VALUE)));

    OtlpGrpcSpanExporter exporter =
        OtlpGrpcSpanExporter.builder()
            .setEndpoint(endpoint)
            .addHeader(APM_KEY_HEADER, appKey)
            .setConnectTimeout(Duration.ofSeconds(3))
            .setTimeout(Duration.ofSeconds(5))
            .build();

    BatchSpanProcessor processor =
        BatchSpanProcessor.builder(new LoggingSpanExporter(exporter))
            .setScheduleDelay(5, TimeUnit.SECONDS)
            .setExporterTimeout(10, TimeUnit.SECONDS)
            .setMaxQueueSize(4096)
            .setMaxExportBatchSize(512)
            .build();

    double ratio = properties.getSampleRatio();
    if (Double.isNaN(ratio) || ratio <= 0) {
      ratio = 0;
    } else if (ratio > 1) {
      ratio = 1;
    }
    Sampler sampler =
        ratio >= 1.0
            ? Sampler.parentBased(Sampler.alwaysOn())
            : Sampler.parentBased(Sampler.traceIdRatioBased(ratio));

    SdkTracerProvider provider =
        SdkTracerProvider.builder()
            .setResource(resource)
            .setSampler(sampler)
            .addSpanProcessor(processor)
            .build();

    OpenTelemetrySdk sdk =
        OpenTelemetrySdk.builder()
            .setTracerProvider(provider)
            .setPropagators(
                ContextPropagators.create(TextMapPropagator.composite(
                    io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator.getInstance())))
            .build();

    log.info(
        "trace: enabled (apmplus=on endpoint={} service={} sampleRatio={})",
        endpoint,
        serviceName,
        ratio);
    return new BuildResult(sdk, provider, exporter, resource, true, mode, serviceName, endpoint);
  }

  private static String normalizeEndpoint(String endpoint) {
    String value = endpoint == null || endpoint.isBlank() ? DEFAULT_ENDPOINT : endpoint.trim();
    if (value.startsWith("http://") || value.startsWith("https://")) {
      return value;
    }
    // APMPlus 4317 为明文 gRPC；没有协议前缀时按 http 处理
    return "http://" + value;
  }

  private static String instanceId() {
    String host;
    try {
      host = InetAddress.getLocalHost().getHostName();
    } catch (Exception e) {
      host = "unknown";
    }
    return host + ":" + ProcessHandle.current().pid();
  }

  /** 是否启用了上报（AppKey 已配置）。 */
  public boolean enabled() {
    return enabled;
  }

  /** 内容捕获开关（只在装配层解析一次，业务代码通过 {@link TraceContent} 使用）。 */
  public CaptureMode captureMode() {
    return captureMode;
  }

  public String serviceName() {
    return serviceName;
  }

  public String endpoint() {
    return endpoint;
  }

  /** 供 Filter / 业务埋点使用的 Tracer；未启用时是 noop Tracer。 */
  public Tracer tracer() {
    return tracer;
  }

  /** 从入站 HTTP 请求头提取 W3C Trace Context（用于把上游 trace 串起来）。 */
  public Context extract(HttpServletRequest request) {
    if (!enabled) {
      return Context.current();
    }
    return openTelemetry
        .getPropagators()
        .getTextMapPropagator()
        .extract(Context.current(), request, REQUEST_GETTER);
  }

  /** 把当前 span 的 W3C traceparent/tracestate 注入出站请求头；未启用或未采样时不写。 */
  public void inject(Map<String, String> carrier) {
    if (!enabled || carrier == null) {
      return;
    }
    openTelemetry.getPropagators().getTextMapPropagator().inject(Context.current(), carrier, MAP_SETTER);
  }

  /** 当前线程正在 recording 的 traceId；无效时返回 null。 */
  public String currentTraceId() {
    SpanContext context = Span.current().getSpanContext();
    return context.isValid() ? context.getTraceId() : null;
  }

  /**
   * 主动探针：发一条最小 span 并 ForceFlush。exported=true 只代表导出器完成 flush（未报错），
   * 不保证 APMPlus 控制台已经能查到；读回仍需控制台按 service.name 人工抽验。
   */
  public TraceCheckResult traceCheck() {
    if (!enabled || tracerProvider == null || probeExporter == null) {
      return new TraceCheckResult(false, false, null, "disabled");
    }
    // 探针不走批量队列（BatchSpanProcessor.forceFlush 可能扫不到刚入队的 span，导致导出失败仍返回成功），
    // 改用临时 SimpleSpanProcessor 直连同款 exporter，让 exported 精确对应本次探针 span 的导出结果。
    ProbeCaptureExporter capture = new ProbeCaptureExporter(new LoggingSpanExporter(probeExporter));
    SdkTracerProvider probeProvider =
        SdkTracerProvider.builder()
            .setResource(resource)
            .addSpanProcessor(SimpleSpanProcessor.create(capture))
            .build();
    Span span =
        probeProvider
            .get(TraceAttrs.INSTRUMENTATION_SCOPE)
            .spanBuilder("etude.trace_check")
            .setSpanKind(SpanKind.INTERNAL)
            .setAttribute(TraceAttrs.ETUDE_PROBE, true)
            .startSpan();
    String traceId = span.getSpanContext().getTraceId();
    span.end();
    CompletableResultCode result = capture.lastResult();
    boolean exported =
        result != null && result.join(5, TimeUnit.SECONDS).isSuccess();
    return new TraceCheckResult(true, exported, traceId, exported ? "flushed" : "export_failed");
  }

  /** 记录探针直连导出的结果码，供 traceCheck 判断是否真的导出成功。 */
  private static final class ProbeCaptureExporter implements SpanExporter {
    private final SpanExporter delegate;
    private volatile CompletableResultCode lastResult;

    private ProbeCaptureExporter(SpanExporter delegate) {
      this.delegate = delegate;
    }

    CompletableResultCode lastResult() {
      return lastResult;
    }

    @Override
    public CompletableResultCode export(Collection<SpanData> spans) {
      CompletableResultCode result = delegate.export(spans);
      this.lastResult = result;
      return result;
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

  /** 进程退出前 ForceFlush 并关闭 SDK，避免队列里的 span 丢失。 */
  @PreDestroy
  @Override
  public void close() {
    if (tracerProvider == null || !closed.compareAndSet(false, true)) {
      return;
    }
    try {
      boolean flushed = tracerProvider.forceFlush().join(5, TimeUnit.SECONDS).isSuccess();
      if (!flushed) {
        log.warn("trace: final flush did not complete before shutdown");
      }
    } catch (Exception e) {
      log.warn("trace: final flush failed ({})", e.getClass().getSimpleName());
    }
    try {
      tracerProvider.shutdown().join(5, TimeUnit.SECONDS).isSuccess();
    } catch (Exception e) {
      log.warn("trace: shutdown failed ({})", e.getClass().getSimpleName());
    }
  }
}
