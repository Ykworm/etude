package com.etude.server.controller;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 网站是纯接口服务（/api/**），本身没有页面。
 * 浏览器直接打开 http://127.0.0.1:8090/ 时，跳到前端开发服务器，避免看到 404 / 500 JSON。
 */
@Controller
public class HomeController {

  private final String frontendUrl;

  public HomeController(@Value("${etude.frontend-url:http://127.0.0.1:5174}") String frontendUrl) {
    this.frontendUrl = frontendUrl;
  }

  /** 浏览器访问根路径时重定向至前端页面入口。 */
  @GetMapping("/")
  public ResponseEntity<Void> home() {
    return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(frontendUrl)).build();
  }
}
