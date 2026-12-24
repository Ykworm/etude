package com.etude.server.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 统一走 sa-token 登录校验：/api/** 都要登录，登录/刷新接口、服务间接口、健康检查、图片读取除外。
 * 权限判定（角色、项目成员、只读）由各接口在业务层自己判。
 * /api/files/** 靠随机文件 ID 不可枚举访问；读图接口返回 JSON 包装，前端再还原成图片。
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

  /** 注册 Sa-Token 登录拦截器，放行登录、内部回调、健康检查与读图接口。 */
  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry
        .addInterceptor(new SaInterceptor(handle -> StpUtil.checkLogin()))
        .addPathPatterns("/api/**")
        .excludePathPatterns(
            "/api/auth/login",
            "/api/auth/refresh",
            "/api/client/auth/token",
            "/api/client/auth/refresh",
            "/api/client/auth/logout",
            "/api/client/bootstrap",
            "/api/client/projects",
            "/api/internal/**",
            "/api/health",
            "/api/files/**");
  }

  /** 配置本地开发跨域白名单（localhost 与 127.0.0.1）。 */
  @Override
  public void addCorsMappings(CorsRegistry registry) {
    registry
        .addMapping("/api/**")
        .allowedOriginPatterns("http://localhost:*", "http://127.0.0.1:*")
        .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
        .allowedHeaders("*")
        .exposedHeaders("X-Request-Id", "X-Trace-Id");
  }
}
