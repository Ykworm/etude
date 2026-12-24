package com.etude.server.observability;

import cn.dev33.satoken.stp.StpUtil;
import com.etude.server.common.RequestIdFilter;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.Scope;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

/**
 * HTTP 入站入口 span：挂在鉴权之前（Sa-Token 拦截器在 DispatcherServlet 内，晚于所有 Filter），
 * 所以 401 / 404 / 409 也能留下入口记录。
 *
 * <p>同时写新旧两套 HTTP 属性（APMPlus 入口分类器可能只认旧 v1.23 键），并提取/透传 W3C
 * traceparent。URL 属性一律不带 query，避免把敏感查询串带进 trace（docs/07 S13）。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class TraceFilter extends OncePerRequestFilter {

  private static final Pattern TENANT_PATH = Pattern.compile("^/api/tenants/([^/]+)(?:/.*)?$");

  private final TracingService tracing;

  public TraceFilter(TracingService tracing) {
    this.tracing = tracing;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    if (!tracing.enabled()) {
      filterChain.doFilter(request, response);
      return;
    }

    String method = request.getMethod();
    String path = request.getRequestURI();
    Context parent = tracing.extract(request);
    Span span =
        tracing
            .tracer()
            .spanBuilder(method + " " + path)
            .setParent(parent)
            .setSpanKind(SpanKind.SERVER)
            .setAttribute(TraceAttrs.HTTP_REQUEST_METHOD, method)
            .setAttribute(TraceAttrs.HTTP_METHOD, method)
            .setAttribute(TraceAttrs.URL_PATH, path)
            .setAttribute(TraceAttrs.HTTP_URL, safeUrl(request, path))
            .setAttribute(TraceAttrs.URL_SCHEME, request.getScheme())
            .setAttribute(TraceAttrs.SERVER_ADDRESS, request.getServerName())
            .setAttribute(TraceAttrs.SERVER_PORT, (long) request.getServerPort())
            .startSpan();

    // traceId 在 span 创建后即确定；提前写响应头，避免响应已提交后 setHeader 被忽略
    SpanContext spanContext = span.getSpanContext();
    if (spanContext.isValid() && spanContext.isSampled()) {
      response.setHeader("X-Trace-Id", spanContext.getTraceId());
    }

    String requestId = (String) request.getAttribute(RequestIdFilter.REQUEST_ID_ATTRIBUTE);
    if (requestId != null) {
      span.setAttribute(TraceAttrs.ETUDE_REQUEST_ID, requestId);
    }
    String tenantId = tenantFromPath(path);
    if (tenantId != null) {
      span.setAttribute(TraceAttrs.ETUDE_TENANT_ID, tenantId);
    }

    boolean failed = false;
    try (Scope ignored = span.makeCurrent()) {
      filterChain.doFilter(request, response);
    } catch (Exception e) {
      failed = true;
      span.recordException(e);
      span.setStatus(StatusCode.ERROR);
      throw e;
    } finally {
      int status = response.getStatus();
      if (failed && status < 400) {
        status = 500;
      }
      span.setAttribute(TraceAttrs.HTTP_RESPONSE_STATUS_CODE, (long) status);
      span.setAttribute(TraceAttrs.HTTP_STATUS_CODE, (long) status);
      if (status >= 500) {
        span.setStatus(StatusCode.ERROR);
      }
      Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
      if (pattern instanceof String route && !route.isBlank()) {
        span.setAttribute(TraceAttrs.HTTP_ROUTE, route);
        span.updateName(method + " " + route);
      }
      String memberId = loginMemberId();
      if (memberId != null) {
        span.setAttribute(TraceAttrs.ETUDE_MEMBER_ID, memberId);
      }
      span.end();
    }
  }

  /** 登录态在 Sa-Token 里，鉴权通过后可从当前请求上下文拿到成员 ID。 */
  private static String loginMemberId() {
    try {
      Object loginId = StpUtil.getLoginIdDefaultNull();
      return loginId == null ? null : loginId.toString();
    } catch (Exception e) {
      // 观测信息拿不到不能影响业务响应
      return null;
    }
  }

  /** scheme://host[:port]/path，不带 query 与 userinfo。 */
  private static String safeUrl(HttpServletRequest request, String path) {
    StringBuilder url = new StringBuilder();
    url.append(request.getScheme()).append("://").append(request.getServerName());
    int port = request.getServerPort();
    boolean defaultPort =
        ("http".equals(request.getScheme()) && port == 80)
            || ("https".equals(request.getScheme()) && port == 443);
    if (!defaultPort && port > 0) {
      url.append(':').append(port);
    }
    url.append(path);
    return url.toString();
  }

  private static String tenantFromPath(String path) {
    if (path == null) {
      return null;
    }
    Matcher matcher = TENANT_PATH.matcher(path);
    if (!matcher.matches()) {
      return null;
    }
    String tenantId = matcher.group(1);
    return tenantId == null || tenantId.isBlank() ? null : tenantId;
  }
}
