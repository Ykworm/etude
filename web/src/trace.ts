/**
 * W3C Trace Context 透传（保守方案）：浏览器只生成 / 透传 traceparent，
 * trace 数据仍由服务端与 doc-service 上报火山引擎 APMPlus。
 *
 * 只包含随机 traceId / spanId，不带令牌、用户原文等任何敏感信息。
 */
function randomHex(bytes: number): string {
  const arr = new Uint8Array(bytes)
  if (globalThis.crypto?.getRandomValues) {
    globalThis.crypto.getRandomValues(arr)
  } else {
    for (let i = 0; i < bytes; i++) {
      arr[i] = Math.floor(Math.random() * 256)
    }
  }
  let hex = Array.from(arr, (b) => b.toString(16).padStart(2, '0')).join('')
  // W3C 要求 traceId / spanId 非全 0
  if (/^0+$/.test(hex)) {
    hex = '0'.repeat(hex.length - 1) + '1'
  }
  return hex
}

/** 生成一条新的 traceparent（version 00，采样标记 01）。 */
export function newTraceparent(): string {
  return `00-${randomHex(16)}-${randomHex(8)}-01`
}

/** 给请求头补上 traceparent（已有则保留，便于 401 重试沿用同一条 trace）。 */
export function withTraceparent(headers: Headers, traceparent?: string): string {
  if (headers.has('traceparent')) {
    return headers.get('traceparent') as string
  }
  const value = traceparent ?? newTraceparent()
  headers.set('traceparent', value)
  return value
}

/** 给 WS URL 追加 traceparent query 参数（doc-service 从 requestParameters 读取作为父上下文）。 */
export function appendTraceparent(url: string, traceparent?: string): string {
  const value = traceparent ?? newTraceparent()
  const separator = url.includes('?') ? '&' : '?'
  return `${url}${separator}traceparent=${encodeURIComponent(value)}`
}
