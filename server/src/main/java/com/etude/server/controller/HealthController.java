package com.etude.server.controller;

import com.etude.server.common.Result;
import com.etude.server.vo.HealthVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

  /** 健康检查接口，供探活脚本与文档服务检测网站可用性。 */
  @GetMapping("/api/health")
  public Result<HealthVO> health() {
    return Result.ok(new HealthVO("ok"));
  }
}
