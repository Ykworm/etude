package com.tako.server.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tako.server.common.BizConstants;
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
  private volatile String adminSessionToken;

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
  public GatewayCustomer getCustomer(String customerId) {
    try {
      JsonNode root = send("GET", "/api/governance/customers/" + encode(customerId), null);
      JsonNode node = root.path("customer");
      if (node.isMissingNode() || node.isNull()) {
        node = root;
      }
      return toCustomer(node);
    } catch (GatewayNotFoundException e) {
      return null;
    }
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
      rateLimit.put("token_reset_duration", BizConstants.QUOTA_RESET_DURATION);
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
  public List<GatewayTeam> listTeams() {
    JsonNode root = send("GET", "/api/governance/teams?limit=1000&offset=0", null);
    List<GatewayTeam> items = new ArrayList<>();
    for (JsonNode node : root.path("teams")) {
      items.add(toTeam(node));
    }
    return items;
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
  public JsonNode getVirtualKey(String virtualKeyId) {
    try {
      JsonNode root = send("GET", "/api/governance/virtual-keys/" + encode(virtualKeyId), null);
      JsonNode key = root.path("virtual_key");
      return key.isMissingNode() || key.isNull() ? root : key;
    } catch (GatewayNotFoundException e) {
      return null;
    }
  }

  @Override
  public void updateVirtualKeyProviderConfigs(String virtualKeyId, JsonNode providerConfigs) {
    ObjectNode body = objectMapper.createObjectNode();
    body.put("allow_all_providers", false);
    body.set(
        "provider_configs",
        providerConfigs == null || providerConfigs.isNull()
            ? objectMapper.createArrayNode()
            : providerConfigs);
    send("PUT", "/api/governance/virtual-keys/" + encode(virtualKeyId), body);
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

  @Override
  public boolean providerExists(String provider) {
    return getProvider(provider) != null;
  }

  @Override
  public void ensureProvider(String provider) {
    if (providerExists(provider)) {
      return;
    }
    ObjectNode body = objectMapper.createObjectNode();
    body.put("provider", provider);
    try {
      send("POST", "/api/providers", body);
    } catch (BusinessException e) {
      if (providerExists(provider)) {
        return;
      }
      throw e;
    }
  }

  @Override
  public void createCustomProvider(String provider, String baseProviderType) {
    if (providerExists(provider)) {
      return;
    }
    ObjectNode body = objectMapper.createObjectNode();
    body.put("provider", provider);
    ObjectNode custom = body.putObject("custom_provider_config");
    custom.put("base_provider_type", baseProviderType);
    try {
      send("POST", "/api/providers", body);
    } catch (BusinessException e) {
      if (providerExists(provider)) {
        return;
      }
      throw e;
    }
  }

  @Override
  public JsonNode getProvider(String provider) {
    try {
      return send("GET", "/api/providers/" + encode(provider), null);
    } catch (GatewayNotFoundException e) {
      return null;
    }
  }

  @Override
  public void updateProviderBaseUrl(String provider, String baseUrl) {
    JsonNode current = getProvider(provider);
    if (current == null) {
      throw new GatewayNotFoundException();
    }
    ObjectNode body = current.deepCopy();
    body.remove("keys");
    ObjectNode network =
        body.has("network_config") && body.get("network_config").isObject()
            ? (ObjectNode) body.get("network_config")
            : body.putObject("network_config");
    network.put("base_url", baseUrl == null ? "" : baseUrl);
    String path = "/api/providers/" + encode(provider);
    if (adminConfigured()) {
      sendAdmin("PUT", path, body);
      return;
    }
    try {
      send("PUT", path, body);
    } catch (BusinessException e) {
      throw mapAdminAuthFailure(e);
    }
  }

  private boolean adminConfigured() {
    String user = properties.getAdminUser();
    String password = properties.getAdminPassword();
    return user != null && !user.isBlank() && password != null && !password.isBlank();
  }

  @Override
  public List<GatewayProviderKey> listProviderKeys(String provider) {
    try {
      JsonNode root = send("GET", "/api/providers/" + encode(provider) + "/keys", null);
      List<GatewayProviderKey> items = new ArrayList<>();
      for (JsonNode node : root.path("keys")) {
        items.add(toProviderKey(node));
      }
      return items;
    } catch (GatewayNotFoundException e) {
      return List.of();
    }
  }

  @Override
  public GatewayProviderKey getProviderKey(String provider, String keyId) {
    try {
      JsonNode root =
          send("GET", "/api/providers/" + encode(provider) + "/keys/" + encode(keyId), null);
      return toProviderKey(root);
    } catch (GatewayNotFoundException e) {
      return null;
    }
  }

  @Override
  public GatewayProviderKey createProviderKey(
      String provider,
      String name,
      String value,
      List<String> models,
      boolean enabled,
      String description) {
    ObjectNode body = objectMapper.createObjectNode();
    body.put("name", name);
    body.put("value", value);
    ArrayNode modelNode = body.putArray("models");
    for (String model : models) {
      modelNode.add(model);
    }
    body.put("enabled", enabled);
    if (description != null && !description.isBlank()) {
      body.put("description", description);
    }
    JsonNode root = send("POST", "/api/providers/" + encode(provider) + "/keys", body);
    return toProviderKey(root);
  }

  @Override
  public GatewayProviderKey updateProviderKey(String provider, String keyId, JsonNode keyBody) {
    JsonNode root =
        send(
            "PUT",
            "/api/providers/" + encode(provider) + "/keys/" + encode(keyId),
            keyBody);
    return toProviderKey(root);
  }

  @Override
  public void deleteProviderKey(String provider, String keyId) {
    try {
      send("DELETE", "/api/providers/" + encode(provider) + "/keys/" + encode(keyId), null);
    } catch (GatewayNotFoundException ignored) {
      // 网关侧已经不存在：按删除成功处理
    }
  }

  @Override
  public void refreshProviderKeyModels(String provider, String keyId) {
    send(
        "POST",
        "/api/providers/" + encode(provider) + "/keys/" + encode(keyId) + "/refresh-models",
        null,
        null,
        false,
        20000);
  }

  @Override
  public List<GatewayModel> listModelsForKey(String provider, String keyId) {
    List<GatewayModel> items = new ArrayList<>();
    int offset = 0;
    int limit = 200;
    while (true) {
      JsonNode root =
          send(
              "GET",
              "/api/models?provider="
                  + encode(provider)
                  + "&keys="
                  + encode(keyId)
                  + "&limit="
                  + limit
                  + "&offset="
                  + offset,
              null);
      JsonNode models = root.path("models");
      int batch = 0;
      for (JsonNode node : models) {
        String name = node.path("name").asText("");
        if (!name.isBlank()) {
          items.add(new GatewayModel(name, node.path("provider").asText(provider)));
        }
        batch++;
      }
      int total = root.path("total").asInt(items.size());
      offset += batch;
      if (batch == 0 || offset >= total) {
        break;
      }
    }
    return items;
  }

  @Override
  public List<GatewayModel> listModels() {
    List<GatewayModel> items = new ArrayList<>();
    int offset = 0;
    int limit = 200;
    while (true) {
      JsonNode root =
          send("GET", "/api/models?limit=" + limit + "&offset=" + offset + "&unfiltered=true", null);
      JsonNode models = root.path("models");
      int batch = 0;
      for (JsonNode node : models) {
        items.add(new GatewayModel(node.path("name").asText(""), node.path("provider").asText("")));
        batch++;
      }
      int total = root.path("total").asInt(items.size());
      offset += batch;
      if (batch == 0 || offset >= total) {
        break;
      }
    }
    return items;
  }

  @Override
  public List<GatewayModelDetail> listModelDetails() {
    List<GatewayModelDetail> items = new ArrayList<>();
    int offset = 0;
    int limit = 200;
    while (true) {
      JsonNode root = send("GET", "/api/models/details?limit=" + limit + "&offset=" + offset, null);
      JsonNode models = root.path("models");
      int batch = 0;
      for (JsonNode node : models) {
        Integer maxInput =
            node.hasNonNull("max_input_tokens") ? node.path("max_input_tokens").asInt() : null;
        Double inputCost =
            node.hasNonNull("input_cost_per_token")
                ? node.path("input_cost_per_token").asDouble()
                : null;
        Double outputCost =
            node.hasNonNull("output_cost_per_token")
                ? node.path("output_cost_per_token").asDouble()
                : null;
        items.add(
            new GatewayModelDetail(
                node.path("name").asText(""),
                node.path("provider").asText(""),
                maxInput,
                inputCost,
                outputCost));
        batch++;
      }
      int total = root.path("total").asInt(items.size());
      offset += batch;
      if (batch == 0 || offset >= total) {
        break;
      }
    }
    return items;
  }

  private static String formatGatewayTime(OffsetDateTime value) {
    return value.atZoneSameInstant(ZONE).toOffsetDateTime().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
  }

  private GatewayProviderKey toProviderKey(JsonNode node) {
    List<String> models = new ArrayList<>();
    JsonNode modelNode = node.path("models");
    if (modelNode.isArray()) {
      for (JsonNode item : modelNode) {
        String name = item.asText("");
        if (!name.isBlank()) {
          models.add(name);
        }
      }
    }
    if (models.isEmpty()) {
      models.add("*");
    }
    boolean enabled = !node.has("enabled") || node.path("enabled").asBoolean(true);
    return new GatewayProviderKey(
        node.path("id").asText(""),
        node.path("name").asText(""),
        maskGatewayValue(node.get("value")),
        models,
        enabled,
        node.path("status").asText(""),
        node);
  }

  /** 网关已打码则原样返回；若偶发明文，本地再打一次码，明文不出接口。 */
  static String maskGatewayValue(JsonNode valueNode) {
    String raw = "";
    if (valueNode != null && !valueNode.isNull()) {
      if (valueNode.isObject()) {
        raw = valueNode.path("value").asText("");
      } else {
        raw = valueNode.asText("");
      }
    }
    if (raw.isBlank()) {
      return "****";
    }
    if (raw.contains("*")) {
      return raw;
    }
    if (raw.length() >= 8) {
      return raw.substring(0, 3) + "..." + raw.substring(raw.length() - 4);
    }
    return "****";
  }

  private GatewayCustomer toCustomer(JsonNode node) {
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
    return new GatewayCustomer(
        node.path("id").asText(""),
        node.path("name").asText(""),
        tokenMaxLimit,
        currentUsage,
        configured);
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

  private JsonNode send(String method, String path, JsonNode body) {
    return send(method, path, body, null, false);
  }

  private JsonNode sendAdmin(String method, String path, JsonNode body) {
    String token = adminSessionToken;
    if (token == null || token.isBlank()) {
      token = loginAdmin();
    }
    try {
      return send(method, path, body, token, false);
    } catch (BusinessException e) {
      Object status = e.getDetails() == null ? null : e.getDetails().get("gatewayStatus");
      if (status instanceof Integer code && code == 401) {
        adminSessionToken = null;
        token = loginAdmin();
        try {
          return send(method, path, body, token, false);
        } catch (BusinessException retry) {
          throw mapAdminAuthFailure(retry);
        }
      }
      throw mapAdminAuthFailure(e);
    }
  }

  private static BusinessException mapAdminAuthFailure(BusinessException error) {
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

  private String loginAdmin() {
    String user = properties.getAdminUser();
    String password = properties.getAdminPassword();
    if (user == null || user.isBlank() || password == null || password.isBlank()) {
      throw new BusinessException(
          ErrorCodes.VALIDATION_FAILED,
          422,
          "自定义接口地址需要网关管理员会话",
          Map.of("field", "baseUrl", "reason", "未配置 TAKO_GATEWAY_ADMIN_USER / TAKO_GATEWAY_ADMIN_PASSWORD"));
    }
    ObjectNode body = objectMapper.createObjectNode();
    body.put("username", user);
    body.put("password", password);
    JsonNode root = send("POST", "/api/session/login", body, null, false);
    String token = root.path("token").asText("");
    if (token.isBlank()) {
      throw new BusinessException(ErrorCodes.GATEWAY_FAILED, 502, "模型网关管理员登录失败");
    }
    adminSessionToken = token;
    return token;
  }

  private JsonNode send(String method, String path, JsonNode body, String bearer, boolean adminCall) {
    return send(method, path, body, bearer, adminCall, properties.getReadTimeoutMs());
  }

  private JsonNode send(
      String method, String path, JsonNode body, String bearer, boolean adminCall, int timeoutMs) {
    URI uri = URI.create(trimTrailingSlash(properties.getBaseUrl()) + path);
    HttpRequest.Builder builder =
        HttpRequest.newBuilder(uri)
            .timeout(Duration.ofMillis(Math.max(500, timeoutMs)))
            .header("Accept", "application/json");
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
    if (status < 200 || status >= 300) {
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
