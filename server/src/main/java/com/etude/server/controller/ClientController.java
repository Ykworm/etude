package com.etude.server.controller;

import com.etude.server.common.BizConstants;
import com.etude.server.common.Result;
import com.etude.server.service.ClientBootstrapService;
import com.etude.server.service.ClientProjectService;
import com.etude.server.vo.ClientBootstrapVO;
import com.etude.server.vo.ClientProjectListVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 客户端启动配置与线上项目列表。鉴权走访问令牌 + 设备标识，不走网页 sa-token。 */
@RestController
@RequestMapping("/api/client")
public class ClientController {

  private final ClientBootstrapService clientBootstrapService;
  private final ClientProjectService clientProjectService;

  public ClientController(
      ClientBootstrapService clientBootstrapService, ClientProjectService clientProjectService) {
    this.clientBootstrapService = clientBootstrapService;
    this.clientProjectService = clientProjectService;
  }

  /** 登录后一次性拉取网关地址、虚拟 Key、模型与项目摘要。 */
  @GetMapping("/bootstrap")
  public Result<ClientBootstrapVO> bootstrap(
      @RequestHeader(value = "Authorization", required = false) String authorization,
      @RequestHeader(value = BizConstants.CLIENT_HEADER_DEVICE_ID, required = false) String deviceId,
      @RequestParam(required = false) Boolean full) {
    return Result.ok(clientBootstrapService.bootstrap(authorization, deviceId, full));
  }

  /** 查询当前成员有权参加的线上项目。 */
  @GetMapping("/projects")
  public Result<ClientProjectListVO> projects(
      @RequestHeader(value = "Authorization", required = false) String authorization,
      @RequestHeader(value = BizConstants.CLIENT_HEADER_DEVICE_ID, required = false) String deviceId,
      @RequestParam(required = false) Integer page,
      @RequestParam(required = false) Integer pageSize,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String source) {
    return Result.ok(
        clientProjectService.list(authorization, deviceId, page, pageSize, q, status, source));
  }
}
