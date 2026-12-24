package com.etude.server.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** 每个响应带 X-Request-Id（实施文档第 2.2 节）。 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

  /** 请求属性名：观测层把同一个 X-Request-Id 写进 span 属性，便于日志与 trace 互查。 */
  public static final String REQUEST_ID_ATTRIBUTE = "etude.requestId";

  /** 为每个 HTTP 请求生成唯一 X-Request-Id 响应头，便于链路追踪与审计关联。 */
  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String requestId = UUID.randomUUID().toString();
    request.setAttribute(REQUEST_ID_ATTRIBUTE, requestId);
    response.setHeader("X-Request-Id", requestId);
    filterChain.doFilter(request, response);
  }
}
