package com.tako.server.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tako.server.common.BusinessException;
import com.tako.server.common.ErrorCodes;
import com.tako.server.config.GatewayProperties;
import com.tako.server.service.GatewayNotFoundException;
import com.tako.server.service.GatewayService;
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
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Bifrost 管理接口调用实现：超时或报错按失败处理，连接失败归为依赖不可用（50301）。 */
@Service
public class GatewayServiceImpl implements GatewayService {

  private static final Logger log = LoggerFactory.getLogger(GatewayServiceImpl.class);
  private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

  private final GatewayProperties properties;
  private final ObjectMapper objectMapper;
  private final HttpClient httpClient;

  public GatewayServiceImpl(GatewayProperties properties, ObjectMapper objectMapper) {
    this.properties = properties;
    this.objectMapper = objectMapper;
    this.httpClient =
        HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(Math.max(200, properties.getConnectTimeoutMs())))
            .version(HttpClient.Version.HTTP_1_1)
            .build();
  }

  @Override
  public GatewayCustomer createCustomer(String name) {
    ObjectNode body = objectMapper.createObjectNode();
    body.put("name", name);
    JsonNode root = send("POST", "/api/governance/customers", body);
    return toCustomer(root.path("customer"));
  }

  @Override
  public GatewayCustomer updateCustomer(String customerId, String name) {
    ObjectNode body = objectMapper.createObjectNode();
    body.put("name", name);
    JsonNode root = send("PUT", "/api/governance/customers/" + encode(customerId), body);
    return toCustomer(root.path("customer"));
  }

  @Override
  public List<GatewayCustomer> listCustomers() {
    JsonNode root = send("GET", "/api/governance/customers?limit=1000&offset=0", null);
    List<GatewayCustomer> items = new ArrayList<>();
    for (JsonNode node : root.path("customers")) {
      items.add(toCustomer(node));
    }
    return items;
  }

  @Override
  public void deleteCustomer(String customerId) {
    try {
      send("DELETE", "/api/governance/customers/" + encode(customerId), null);
    } catch (GatewayNotFoundException ignored) {
      // 网关侧已经不存在：按删除成功处理（幂等）
    }
  }

  @Override
  public GatewayTeam createTeam(String name, String customerId) {
    ObjectNode body = objectMapper.createObjectNode();
    body.put("name", name);
    body.put("customer_id", customerId);
    JsonNode root = send("POST", "/api/governance/teams", body);
    return toTeam(root.path("team"));
  }

  @Override
  public GatewayTeam updateTeam(String teamId, String name, Long tokenMaxLimit) {
    ObjectNode body = objectMapper.createObjectNode();
    if (name != null) {
      body.put("name", name);
    }
    if (tokenMaxLimit != null) {
      ObjectNode rateLimit = body.putObject("rate_limit");
      rateLimit.put("token_max_limit", tokenMaxLimit);
      rateLimit.put("token_reset_duration", "1M");
    }
    JsonNode root = send("PUT", "/api/governance/teams/" + encode(teamId), body);
    return toTeam(root.path("team"));
  }

  @Override
  public GatewayTeam getTeam(String teamId) {
    JsonNode root = send("GET", "/api/governance/teams/" + encode(teamId), null);
    return toTeam(root.path("team"));
  }

  @Override
  public void deleteTeam(String teamId) {
    try {
      send("DELETE", "/api/governance/teams/" + encode(teamId), null);
    } catch (GatewayNotFoundException ignored) {
      // 网关侧已经不存在：按删除成功处理（幂等）
    }
  }

  @Override
  public GatewayVirtualKey createVirtualKey(
      String name, String teamId, String customerId, OffsetDateTime expiresAt) {
    ObjectNode body = objectMapper.createObjectNode();
    body.put("name", name);
    if (teamId != null && !teamId.isBlank()) {
      body.put("team_id", teamId);
    } else if (customerId != null && !customerId.isBlank()) {
      body.put("customer_id", customerId);
    }
    if (expiresAt != null) {
      body.put(
          "expires_at",
          expiresAt.atZoneSameInstant(ZONE).toOffsetDateTime().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
    }
    JsonNode root = send("POST", "/api/governance/virtual-keys", body);
    return toVirtualKey(root.path("virtual_key"));
  }

  @Override
  public GatewayVirtualKey updateVirtualKey(
      String virtualKeyId, String teamId, String customerId, Boolean active) {
    ObjectNode body = objectMapper.createObjectNode();
    if (teamId != null && !teamId.isBlank()) {
      body.put("team_id", teamId);
    } else if (customerId != null && !customerId.isBlank()) {
      body.put("customer_id", customerId);
    }
    if (active != null) {
      body.put("is_active", active);
    }
    JsonNode root =
        send("PUT", "/api/governance/virtual-keys/" + encode(virtualKeyId), body);
    return toVirtualKey(root.path("virtual_key"));
  }

  @Override
  public GatewayVirtualKey rotateVirtualKey(String virtualKeyId) {
    ObjectNode body = objectMapper.createObjectNode();
    JsonNode root =
        send("POST", "/api/governance/virtual-keys/" + encode(virtualKeyId) + "/rotate", body);
    return toVirtualKey(root.path("virtual_key"));
  }

  @Override
  public void deleteVirtualKey(String virtualKeyId) {
    try {
      send("DELETE", "/api/governance/virtual-keys/" + encode(virtualKeyId), null);
    } catch (GatewayNotFoundException ignored) {
      // 网关侧已经不存在：按删除成功处理（幂等）
    }
  }

  @Override
  public List<GatewayVirtualKey> listVirtualKeys() {
    JsonNode root = send("GET", "/api/governance/virtual-keys?limit=1000&offset=0", null);
    List<GatewayVirtualKey> items = new ArrayList<>();
    for (JsonNode node : root.path("virtual_keys")) {
      items.add(toVirtualKey(node));
    }
    return items;
  }

  @Override
  public List<GatewayLogRow> listLogs(
      String virtualKeyId, OffsetDateTime from, OffsetDateTime to) {
    StringBuilder path = new StringBuilder("/api/logs?limit=1000&offset=0");
    if (virtualKeyId != null && !virtualKeyId.isBlank()) {
      path.append("&virtual_key_ids=").append(encode(virtualKeyId));
    }
    if (from != null) {
      path.append("&start_time=").append(encode(formatGatewayTime(from)));
    }
    if (to != null) {
      path.append("&end_time=").append(encode(formatGatewayTime(to)));
    }
    JsonNode root = send("GET", path.toString(), null);
    List<GatewayLogRow> rows = new ArrayList<>();
    for (JsonNode node : root.path("logs")) {
      String timestamp = node.path("timestamp").asText("");
      long tokens =
          node.has("total_tokens")
              ? node.path("total_tokens").asLong(0)
              : node.path("tokens").asLong(0);
      String model = node.path("model").asText(node.path("model_id").asText(""));
      rows.add(new GatewayLogRow(timestamp, tokens, model));
    }
    return rows;
  }

  private static String formatGatewayTime(OffsetDateTime value) {
    return value.atZoneSameInstant(ZONE).toOffsetDateTime().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
  }

  private GatewayCustomer toCustomer(JsonNode node) {
    return new GatewayCustomer(node.path("id").asText(""), node.path("name").asText(""));
  }

  private GatewayTeam toTeam(JsonNode node) {
    String id = node.path("id").asText("");
    String name = node.path("name").asText("");
    String customerId = node.path("customer_id").asText("");
    JsonNode rateLimit = node.path("rate_limit");
    Long tokenMaxLimit = null;
    long currentUsage = 0L;
    if (rateLimit != null && !rateLimit.isMissingNode() && !rateLimit.isNull()) {
      if (rateLimit.hasNonNull("token_max_limit")) {
        tokenMaxLimit = rateLimit.path("token_max_limit").asLong();
      }
      if (rateLimit.hasNonNull("token_current_usage")) {
        currentUsage = rateLimit.path("token_current_usage").asLong();
      }
    }
    boolean configured = tokenMaxLimit != null && tokenMaxLimit > 0;
    return new GatewayTeam(id, name, customerId, tokenMaxLimit, currentUsage, configured);
  }

  private GatewayVirtualKey toVirtualKey(JsonNode node) {
    return new GatewayVirtualKey(
        node.path("id").asText(""),
        node.path("name").asText(""),
        node.path("value").asText(null),
        node.path("is_active").asBoolean(true),
        node.path("expires_at").asText(null),
        node.path("rotated_at").asText(null));
  }

  private JsonNode send(String method, String path, ObjectNode body) {
    URI uri = URI.create(trimTrailingSlash(properties.getBaseUrl()) + path);
    HttpRequest.Builder builder =
        HttpRequest.newBuilder(uri)
            .timeout(Duration.ofMillis(Math.max(500, properties.getReadTimeoutMs())))
            .header("Accept", "application/json");
    if (properties.getApiKey() != null && !properties.getApiKey().isBlank()) {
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
    if (status < 200 || status >= 300) {
      log.warn("gateway call failed: {} {} -> HTTP {}", method, path, status);
      if (status == 404) {
        throw new GatewayNotFoundException();
      }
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

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  private static String trimTrailingSlash(String value) {
    if (value == null || value.isBlank()) {
      return "http://127.0.0.1:8080";
    }
    return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
  }
}
