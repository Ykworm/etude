package com.etude.server.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.etude.server.service.GatewayService;
import com.etude.server.service.impl.gateway.BifrostHttpClient;
import java.util.List;
import org.junit.jupiter.api.Test;

class GatewayServiceImplLogTokensTest {

  private final ObjectMapper objectMapper = new ObjectMapper();

  @Test
  void readsNestedTokenUsageTotalTokens() throws Exception {
    JsonNode node =
        objectMapper.readTree(
            "{\"timestamp\":\"2026-12-24T14:08:16Z\","
                + "\"token_usage\":{\"prompt_tokens\":13,\"completion_tokens\":16,\"total_tokens\":29}}");
    assertEquals(29L, GatewayServiceImpl.logTokens(node));
  }

  @Test
  void fallsBackToPromptPlusCompletionWhenTotalMissing() throws Exception {
    JsonNode node =
        objectMapper.readTree(
            "{\"token_usage\":{\"prompt_tokens\":13,\"completion_tokens\":16}}");
    assertEquals(29L, GatewayServiceImpl.logTokens(node));
  }

  @Test
  void fallsBackToTopLevelTotalTokens() throws Exception {
    JsonNode node = objectMapper.readTree("{\"total_tokens\":42}");
    assertEquals(42L, GatewayServiceImpl.logTokens(node));
  }

  @Test
  void fallsBackToLegacyTokensField() throws Exception {
    JsonNode node = objectMapper.readTree("{\"tokens\":7}");
    assertEquals(7L, GatewayServiceImpl.logTokens(node));
  }

  @Test
  void missingTokenFieldsReturnZero() throws Exception {
    JsonNode node = objectMapper.readTree("{\"timestamp\":\"2026-12-24T14:08:16Z\"}");
    assertEquals(0L, GatewayServiceImpl.logTokens(node));
  }

  @Test
  void listLogsParsesBifrostV292TokenUsage() throws Exception {
    BifrostHttpClient client = mock(BifrostHttpClient.class);
    JsonNode response =
        objectMapper.readTree(
            "{\"logs\":["
                + "{\"timestamp\":\"2026-12-24T14:10:11.649267Z\",\"model\":\"mimo-v2.6-flash\","
                + "\"token_usage\":{\"prompt_tokens\":22127,\"completion_tokens\":33,\"total_tokens\":22160}},"
                + "{\"timestamp\":\"2026-12-24T14:10:11.642231Z\",\"model\":\"mimo-v2.6-flash\","
                + "\"token_usage\":{\"prompt_tokens\":147,\"completion_tokens\":69,\"total_tokens\":216}}"
                + "]}");
    when(client.send(eq("GET"), anyString(), any())).thenReturn(response);
    GatewayServiceImpl service = new GatewayServiceImpl(client, objectMapper);

    List<GatewayService.GatewayLogRow> rows = service.listLogs("vk-1", null, null);

    assertEquals(2, rows.size());
    assertEquals(22160L, rows.get(0).tokens());
    assertEquals(216L, rows.get(1).tokens());
    assertEquals("mimo-v2.6-flash", rows.get(0).model());
  }
}
