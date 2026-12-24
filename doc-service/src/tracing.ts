/**
 * 火山引擎 APMPlus（OpenTelemetry OTLP/gRPC）接入。
 *
 * - ETUDE_APMPLUS_APP_KEY 为空 → 整体 noop，不建 exporter、不发网络请求
 * - 端点明文 4317，鉴权只带 gRPC metadata 头 x-byteapm-appkey（Key 不写日志）
 * - resource 固定 service.name / service.instance.id / apmplus.business_type=gen_ai
 * - 只导 trace；metrics / logs 未启用
 */
import { hostname } from 'node:os';
import { Metadata } from '@grpc/grpc-js';
import {
  context,
  diag,
  DiagConsoleLogger,
  DiagLogLevel,
  propagation,
  Span,
  SpanKind,
  SpanStatusCode,
  trace,
  Tracer,
} from '@opentelemetry/api';
import { OTLPTraceExporter } from '@opentelemetry/exporter-trace-otlp-grpc';
import { Resource } from '@opentelemetry/resources';
import { NodeSDK } from '@opentelemetry/sdk-node';
import { ATTR_SERVICE_NAME } from '@opentelemetry/semantic-conventions';

export const SERVICE_NAME = 'etude-doc-service';
const DEFAULT_ENDPOINT = 'apmplus-cn-beijing.volces.com:4317';
const APP_KEY_HEADER = 'x-byteapm-appkey';
const TRACER_VERSION = '0.1.0';

let sdk: NodeSDK | null = null;
let enabled = false;
let endpoint = DEFAULT_ENDPOINT;
let tracer: Tracer = trace.getTracer(SERVICE_NAME, TRACER_VERSION);

function normalizeEndpoint(value: string | undefined): string {
  const trimmed = value?.trim() || DEFAULT_ENDPOINT;
  if (trimmed.startsWith('http://') || trimmed.startsWith('https://')) {
    return trimmed;
  }
  // APMPlus 4317 是明文 gRPC；没有协议前缀时按 http 处理
  return `http://${trimmed}`;
}

function buildSdk(appKey: string, target: string): NodeSDK {
  const metadata = new Metadata();
  metadata.set(APP_KEY_HEADER, appKey);
  const exporter = new OTLPTraceExporter({
    url: target,
    metadata,
    timeoutMillis: 5000,
  });
  const resource = new Resource({
    [ATTR_SERVICE_NAME]: SERVICE_NAME,
    'service.instance.id': `${hostname()}:${process.pid}`,
    'apmplus.business_type': 'gen_ai',
  });
  return new NodeSDK({
    resource,
    traceExporter: exporter,
  });
}

/** 进程启动时装配一次；AppKey 缺失只打一行 disabled，不建任何 exporter。 */
export function startTracing(): void {
  const appKey = (process.env.ETUDE_APMPLUS_APP_KEY ?? '').trim();
  endpoint = normalizeEndpoint(process.env.ETUDE_APMPLUS_ENDPOINT);
  if (!appKey) {
    enabled = false;
    console.log('trace: disabled (ETUDE_APMPLUS_APP_KEY 未配置)');
    return;
  }
  try {
    // 让 OTLP 导出失败可见（只打错误级别，不打印 metadata / AppKey）
    diag.setLogger(new DiagConsoleLogger(), DiagLogLevel.ERROR);
    sdk = buildSdk(appKey, endpoint);
    sdk.start();
    enabled = true;
    tracer = trace.getTracer(SERVICE_NAME, TRACER_VERSION);
    console.log(`trace: enabled (apmplus=on endpoint=${endpoint} service=${SERVICE_NAME})`);
  } catch (err) {
    enabled = false;
    sdk = null;
    console.warn(`trace: init failed (${err instanceof Error ? err.message : 'unknown'})`);
  }
}

export function tracingEnabled(): boolean {
  return enabled;
}

/** 进程退出前刷出队列并关闭 SDK。 */
export async function stopTracing(): Promise<void> {
  if (!sdk) {
    return;
  }
  try {
    await sdk.shutdown();
  } catch (err) {
    console.warn(`trace: shutdown failed (${err instanceof Error ? err.message : 'unknown'})`);
  }
  sdk = null;
  enabled = false;
}

export type SpanOptions = {
  kind?: SpanKind;
  /** 从 WS URL query 等位置传入的 W3C traceparent，作为父上下文；没有就起新根 span。 */
  parentTraceparent?: string | null;
  attributes?: Record<string, string | number | boolean>;
};

/** 开启一个活跃 span 执行异步逻辑；异常记录到 span 后原样抛出（观测失败不影响业务）。 */
export async function withSpan<T>(
  name: string,
  fn: (span: Span) => Promise<T>,
  options: SpanOptions = {},
): Promise<T> {
  const parentTraceparent = options.parentTraceparent?.trim();
  const parentContext = parentTraceparent
    ? propagation.extract(context.active(), { traceparent: parentTraceparent })
    : context.active();
  return context.with(parentContext, () =>
    tracer.startActiveSpan(
      name,
      {
        kind: options.kind ?? SpanKind.INTERNAL,
        attributes: options.attributes,
      },
      async (span) => {
        try {
          const result = await fn(span);
          span.setStatus({ code: SpanStatusCode.OK });
          return result;
        } catch (err) {
          span.recordException(err instanceof Error ? err : String(err));
          span.setStatus({
            code: SpanStatusCode.ERROR,
            message: err instanceof Error ? err.message : 'unknown',
          });
          throw err;
        } finally {
          span.end();
        }
      },
    ),
  );
}

/** 把当前上下文的 W3C traceparent/tracestate 写进出站请求头（不发 baggage / 凭据）。 */
export function traceHeaders(): Record<string, string> {
  const carrier: Record<string, string> = {};
  propagation.inject(context.active(), carrier);
  return carrier;
}
