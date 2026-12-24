package com.etude.server.observability;

import io.opentelemetry.api.common.AttributeKey;

/**
 * span 属性键统一定义。
 *
 * <p>标准字段逐字取自 OTel 语义约定；APMPlus AI 视图的伴生键照官方约定；自家业务标签统一用 {@code etude.*}
 * 命名空间，避免与行业属性撞名。
 */
public final class TraceAttrs {

  private TraceAttrs() {}

  public static final String INSTRUMENTATION_SCOPE = "etude-server";
  public static final String APMPLUS_BUSINESS_TYPE_VALUE = "gen_ai";

  // Resource
  public static final AttributeKey<String> SERVICE_NAME = AttributeKey.stringKey("service.name");
  public static final AttributeKey<String> SERVICE_INSTANCE_ID =
      AttributeKey.stringKey("service.instance.id");
  public static final AttributeKey<String> APMPLUS_BUSINESS_TYPE =
      AttributeKey.stringKey("apmplus.business_type");

  // 业务标签（高基数，只放 span 属性，不放 metric label）
  public static final AttributeKey<String> ETUDE_TENANT_ID = AttributeKey.stringKey("etude.tenant_id");
  public static final AttributeKey<String> ETUDE_MEMBER_ID = AttributeKey.stringKey("etude.member_id");
  public static final AttributeKey<String> ETUDE_EXPERT_ID = AttributeKey.stringKey("etude.expert_id");
  public static final AttributeKey<String> ETUDE_RUN_ID = AttributeKey.stringKey("etude.run_id");
  public static final AttributeKey<String> ETUDE_REQUEST_ID =
      AttributeKey.stringKey("etude.request_id");
  public static final AttributeKey<String> ETUDE_DOCUMENT_ID =
      AttributeKey.stringKey("etude.document_id");
  public static final AttributeKey<Boolean> ETUDE_PROBE = AttributeKey.booleanKey("etude.probe");
  public static final AttributeKey<Boolean> ETUDE_CONTENT_TRUNCATED =
      AttributeKey.booleanKey("etude.content.truncated");
  public static final AttributeKey<String> ETUDE_USAGE_SCOPE =
      AttributeKey.stringKey("etude.usage.scope");

  // HTTP 语义约定（新版）
  public static final AttributeKey<String> HTTP_REQUEST_METHOD =
      AttributeKey.stringKey("http.request.method");
  public static final AttributeKey<String> HTTP_ROUTE = AttributeKey.stringKey("http.route");
  public static final AttributeKey<Long> HTTP_RESPONSE_STATUS_CODE =
      AttributeKey.longKey("http.response.status_code");
  public static final AttributeKey<String> URL_PATH = AttributeKey.stringKey("url.path");
  public static final AttributeKey<String> URL_SCHEME = AttributeKey.stringKey("url.scheme");
  public static final AttributeKey<String> SERVER_ADDRESS = AttributeKey.stringKey("server.address");
  public static final AttributeKey<Long> SERVER_PORT = AttributeKey.longKey("server.port");

  // HTTP 语义约定（v1.23 旧键；APMPlus 入口分类器可能只认旧键，双写）
  public static final AttributeKey<String> HTTP_METHOD = AttributeKey.stringKey("http.method");
  public static final AttributeKey<String> HTTP_URL = AttributeKey.stringKey("http.url");
  public static final AttributeKey<Long> HTTP_STATUS_CODE = AttributeKey.longKey("http.status_code");

  // APMPlus AI 视图伴生键（规范主键之外的双写别名）
  public static final AttributeKey<String> GEN_AI_OPERATION_NAME =
      AttributeKey.stringKey("gen_ai.operation.name");
  public static final AttributeKey<String> GEN_AI_SPAN_KIND =
      AttributeKey.stringKey("gen_ai.span.kind");
  public static final AttributeKey<String> GEN_AI_SYSTEM = AttributeKey.stringKey("gen_ai.system");
  public static final AttributeKey<String> GEN_AI_REQUEST_MODEL =
      AttributeKey.stringKey("gen_ai.request.model");
  public static final AttributeKey<String> GEN_AI_RESPONSE_MODEL =
      AttributeKey.stringKey("gen_ai.response.model");
  public static final AttributeKey<Long> GEN_AI_USAGE_INPUT_TOKENS =
      AttributeKey.longKey("gen_ai.usage.input_tokens");
  public static final AttributeKey<Long> GEN_AI_USAGE_OUTPUT_TOKENS =
      AttributeKey.longKey("gen_ai.usage.output_tokens");
  public static final AttributeKey<Long> GEN_AI_USAGE_TOTAL_TOKENS =
      AttributeKey.longKey("gen_ai.usage.total_tokens");
  public static final AttributeKey<Long> GEN_AI_USAGE_PROMPT_TOKENS =
      AttributeKey.longKey("gen_ai.usage.prompt_tokens");
  public static final AttributeKey<Long> GEN_AI_USAGE_COMPLETION_TOKENS =
      AttributeKey.longKey("gen_ai.usage.completion_tokens");
  public static final AttributeKey<String> GEN_AI_RESPONSE_FINISH_REASON =
      AttributeKey.stringKey("gen_ai.response.finish_reason");
  public static final AttributeKey<String> GEN_AI_SESSION_ID =
      AttributeKey.stringKey("gen_ai.session.id");
  public static final AttributeKey<String> GEN_AI_CONVERSATION_ID =
      AttributeKey.stringKey("gen_ai.conversation.id");
  public static final AttributeKey<String> GEN_AI_USER_ID =
      AttributeKey.stringKey("gen_ai.user.id");
  public static final AttributeKey<String> RUNINFO_NAME = AttributeKey.stringKey("runinfo.name");
  public static final AttributeKey<String> RUNINFO_COMPONENT =
      AttributeKey.stringKey("runinfo.component");

  // 内容捕获（仅在开了内容开关并脱敏后才写）
  public static final AttributeKey<String> GEN_AI_INPUT_MESSAGES =
      AttributeKey.stringKey("gen_ai.input.messages");
  public static final AttributeKey<String> GEN_AI_OUTPUT_MESSAGES =
      AttributeKey.stringKey("gen_ai.output.messages");
  public static final AttributeKey<String> GEN_AI_SYSTEM_INSTRUCTIONS =
      AttributeKey.stringKey("gen_ai.system_instructions");
}
