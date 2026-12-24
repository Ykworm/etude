package com.etude.server.controller;

import com.etude.server.common.Result;
import com.etude.server.observability.TraceCheckResult;
import com.etude.server.observability.TracingService;
import com.etude.server.vo.TraceCheckVO;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 仅 dev profile 注册的观测探针（/api/** 默认受 sa-token 登录保护）。
 * 启动参数加 --spring.profiles.active=dev 后才存在；生产不注册。
 */
@Profile("dev")
@RestController
@RequestMapping("/api/dev")
public class DevTraceCheckController {

  private final TracingService tracingService;

  public DevTraceCheckController(TracingService tracingService) {
    this.tracingService = tracingService;
  }

  /** 发一条最小 span 并 ForceFlush，返回配置是否生效与 traceId 方便控制台检索。 */
  @PostMapping("/trace-check")
  public Result<TraceCheckVO> traceCheck() {
    TraceCheckResult result = tracingService.traceCheck();
    return Result.ok(
        new TraceCheckVO(result.enabled(), result.exported(), result.traceId(), result.detail()));
  }
}
