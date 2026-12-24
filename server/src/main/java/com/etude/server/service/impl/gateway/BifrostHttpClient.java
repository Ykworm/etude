package com.etude.server.service.impl.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.etude.server.common.BusinessException;
import com.etude.server.common.ErrorCodes;
import com.etude.server.config.GatewayProperties;
import com.etude.server.observability.TraceAttrs;
import com.etude.server.observability.TracingService;
import com.etude.server.service.GatewayNotFoundException;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Scope;
import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Bifrost HTTP 传输客户端：封装连接池、SetupToken / 管理员会话鉴权、超时与错误码映射。 */
@Component
public class BifrostHttpClient {

  private static final Logger log = LoggerFactory.getLogger(BifrostHttpClient.class);

  private final GatewayProperties properties;
  private final ObjectMapper objectMapper;
  private final TracingService tracingService;
  private final HttpClient httpClient;
  private volatile String adminSessionToken;

  public BifrostHttpClient(
      GatewayProperties properties, ObjectMapper objectMapper, TracingService tracingService) {
    this.properties = properties;
    this.objectMapper = objectMapper;
    this.tracingService = tracingService;
    this.httpClient =
        HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(Math.max(200, properties.getConnectTimeoutMs())))
            .version(HttpClient.Version.HTTP_1_1)
            .build();
  }

  /** 创建新的 JSON 对象节点。 */
  public ObjectNode newObject() {
    return objectMapper.createObjectNode();
  }

  /** 判断是否配置了网关管理员账号密码。 */
  public boolean adminConfigured() {
    return properties.getAdminUser() != null
        && !properties.getAdminUser().isBlank()
        && properties.getAdminPassword() != null
        && !properties.getAdminPassword().isBlank();
  }

  /** URL 路径段编码。 */
  public static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  /** 发送常规管理接口请求。 */
  public JsonNode send(String method, String path, JsonNode body) {
    return send(method, path, body, null, properties.getReadTimeoutMs());
  }

  /** 使用指定超时发送请求。 */
  public JsonNode sendWithTimeout(String method, String path, JsonNode body, int timeoutMs) {
    return send(method, path, body, null, timeoutMs);
  }

  /** 使用管理员会话调用受保护的网关接口，401 时自动重登重试一次。 */
  public JsonNode sendAdmin(String method, String path, JsonNode body) {
    String token = adminSessionToken;
    if (token == null || token.isBlank()) {
      token = loginAdmin();
    }
    try {
      return send(method, path, body, token, properties.getReadTimeoutMs());
    } catch (BusinessException e) {
      Object status = e.getDetails() == null ? null : e.getDetails().get("gatewayStatus");
      if (status instanceof Integer code && code == 401) {
        adminSessionToken = null;
        token = loginAdmin();
        try {
          return send(method, path, body, token, properties.getReadTimeoutMs());
        } catch (BusinessException retry) {
          throw mapAdminAuthFailure(retry);
        }
      }
      throw mapAdminAuthFailure(e);
    }
  }

  private String loginAdmin() {
    String user = properties.getAdminUser();
    String password = properties.getAdminPassword();
    if (user == null || user.isBlank() || password == null || password.isBlank()) {
      throw new BusinessException(
          ErrorCodes.VALIDATION_FAILED,
          422,
          "自定义接口地址需要网关管理员会话",
          Map.of("field", "baseUrl", "reason", "未配置 ETUDE_GATEWAY_ADMIN_USER / ETUDE_GATEWAY_ADMIN_PASSWORD"));
    }
    ObjectNode body = objectMapper.createObjectNode();
    body.put("username", user);
    body.put("password", password);
    JsonNode root = send("POST", "/api/session/login", body, null, properties.getReadTimeoutMs());
    String token = root.path("token").asText("");
    if (token.isBlank()) {
      throw new BusinessException(ErrorCodes.GATEWAY_FAILED, 502, "模型网关管理员登录失败");
    }
    adminSessionToken = token;
    return token;
  }

  /** 将网关 401/403 映射为需要网关管理员会话的业务校验异常。 */
  public static BusinessException mapAdminAuthFailure(BusinessException error) {
    Object status = error.getDetails() == null ? null : error.getDetails().get("gatewayStatus");
    if (status instanceof Integer code && (code == 401 || code == 403)) {
      return new BusinessException(
          ErrorCodes.VALIDATION_FAILED,
          422,
          "自定义接口地址需要已登录的网关管理员会话",
          Map.of("field", "baseUrl", "gatewayStatus", code));
    }
    return error;
  }

  private JsonNode send(
      String method, String path, JsonNode body, String bearer, int timeoutMs) {
    String tracePath = path == null ? "" : path.split("\\?", 2)[0];
    URI uri = URI.create(trimTrailingSlash(properties.getBaseUrl()) + path);
    Span span =
        tracingService
            .tracer()
            .spanBuilder("HTTP " + method + " " + tracePath)
            .setSpanKind(SpanKind.CLIENT)
            .setAttribute(TraceAttrs.HTTP_REQUEST_METHOD, method)
            .setAttribute(TraceAttrs.HTTP_METHOD, method)
            .setAttribute(TraceAttrs.HTTP_ROUTE, tracePath)
            .setAttribute(TraceAttrs.HTTP_URL, safeUrl(uri, tracePath))
            .setAttribute(TraceAttrs.SERVER_ADDRESS, uri.getHost() == null ? "" : uri.getHost())
            .setAttribute(TraceAttrs.SERVER_PORT, (long) uri.getPort())
            .startSpan();
    try (Scope ignored = span.makeCurrent()) {
      return doSend(method, path, uri, body, bearer, timeoutMs, span);
    } catch (RuntimeException e) {
      span.recordException(e);
      span.setStatus(StatusCode.ERROR);
      throw e;
    } finally {
      span.end();
    }
  }

  private JsonNode doSend(
      String method, String path, URI uri, JsonNode body, String bearer, int timeoutMs, Span span) {
    HttpRequest.Builder builder =
        HttpRequest.newBuilder(uri)
            .timeout(Duration.ofMillis(Math.max(500, timeoutMs)))
            .header("Accept", "application/json");
    // 透传当前 trace 的 W3C traceparent/tracestate；只透传 trace context，不带 baggage/凭据
    Map<String, String> traceHeaders = new LinkedHashMap<>();
    tracingService.inject(traceHeaders);
    traceHeaders.forEach(builder::header);
    if (bearer != null && !bearer.isBlank()) {
      builder.header("Authorization", "Bearer " + bearer);
    } else if (properties.getApiKey() != null && !properties.getApiKey().isBlank()) {
      builder.header("Authorization", "Bearer " + properties.getApiKey());
    }
    if (properties.getSetupToken() != null && !properties.getSetupToken().isBlank()) {
      builder.header("X-Bifrost-Setup-Token", properties.getSetupToken());
    }
    try {
      if (body != null) {
        builder.header("Content-Type", "application/json");
        builder.method(method, HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));
      } else {
        builder.method(method, HttpRequest.BodyPublishers.noBody());
      }
    } catch (Exception e) {
      throw new BusinessException(ErrorCodes.INTERNAL, 500, "网关请求构造失败");
    }
    HttpResponse<String> response;
    try {
      response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    } catch (HttpTimeoutException e) {
      log.warn("gateway timeout: {} {}", method, path);
      throw new BusinessException(ErrorCodes.GATEWAY_FAILED, 502, "模型网关调用失败");
    } catch (ConnectException e) {
      log.warn("gateway unavailable: {} {}", method, path);
      throw new BusinessException(ErrorCodes.DEPENDENCY_UNAVAILABLE, 503, "模型网关不可用");
    } catch (IOException e) {
      log.warn("gateway unavailable: {} {} ({})", method, path, e.getClass().getSimpleName());
      throw new BusinessException(ErrorCodes.DEPENDENCY_UNAVAILABLE, 503, "模型网关不可用");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new BusinessException(ErrorCodes.DEPENDENCY_UNAVAILABLE, 503, "模型网关不可用");
    }
    int status = response.statusCode();
    span.setAttribute(TraceAttrs.HTTP_RESPONSE_STATUS_CODE, (long) status);
    span.setAttribute(TraceAttrs.HTTP_STATUS_CODE, (long) status);
    if (status < 200 || status >= 300) {
      span.setStatus(StatusCode.ERROR);
      if (status == 404) {
        throw new GatewayNotFoundException();
      }
      log.warn("gateway call failed: {} {} -> HTTP {}", method, path, status);
      throw new BusinessException(
          ErrorCodes.GATEWAY_FAILED,
          502,
          "模型网关调用失败",
          Map.of("gatewayStatus", status));
    }
    String text = response.body();
    if (text == null || text.isBlank()) {
      return objectMapper.createObjectNode();
    }
    try {
      return objectMapper.readTree(text);
    } catch (Exception e) {
      log.warn("gateway returned non-json: {} {} -> HTTP {}", method, path, status);
      throw new BusinessException(ErrorCodes.GATEWAY_FAILED, 502, "模型网关调用失败");
    }
  }

  /** 出站 HTTP 的 http.url 属性：只保留 scheme://host[:port]/path，不带 query 与 userinfo。 */
  private static String safeUrl(URI uri, String tracePath) {
    StringBuilder url = new StringBuilder();
    url.append(uri.getScheme() == null ? "http" : uri.getScheme()).append("://");
    url.append(uri.getHost() == null ? "" : uri.getHost());
    int port = uri.getPort();
    boolean defaultPort =
        ("http".equals(uri.getScheme()) && port == 80)
            || ("https".equals(uri.getScheme()) && port == 443);
    if (!defaultPort && port > 0) {
      url.append(':').append(port);
    }
    url.append(tracePath);
    return url.toString();
  }

  private static String trimTrailingSlash(String value) {
    if (value == null || value.isBlank()) {
      return "http://127.0.0.1:8080";
    }
    return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
  }
}
