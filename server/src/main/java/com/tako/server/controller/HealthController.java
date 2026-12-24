package com.tako.server.controller;

import com.tako.server.common.Result;
import com.tako.server.vo.HealthVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

  @GetMapping("/api/health")
  public Result<HealthVO> health() {
    return Result.ok(new HealthVO("ok"));
  }
}
