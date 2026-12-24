package com.etude.server.observability;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 火山引擎 APMPlus（OpenTelemetry OTLP/gRPC）接入配置。
 *
 * <p>AppKey 为空时整体 noop；AppKey 只进导出器请求头，不写日志、不进 span 属性。
 */
@Component
@ConfigurationProperties(prefix = "etude.apm")
public class ApmProperties {

  /** 火山云 APMPlus 控制台的应用 AppKey（对应请求头 X-ByteAPM-AppKey）。 */
  private String appKey = "";
  /** OTLP/gRPC 端点；无协议前缀时按明文 http 处理。 */
  private String endpoint = "apmplus-cn-beijing.volces.com:4317";
  /** 服务名；改服务名等于换一个观测实体，上线后不要随意改。 */
  private String serviceName = "etude-server";
  /** 采样率 0~1；本地与演示默认全采。 */
  private double sampleRatio = 1.0d;
  /** 内容捕获开关：NO_CONTENT（默认）/ SPAN_ONLY / SPAN_AND_EVENT / EVENT_ONLY。 */
  private String captureContent = "NO_CONTENT";

  public String getAppKey() {
    return appKey;
  }

  public void setAppKey(String appKey) {
    this.appKey = appKey;
  }

  public String getEndpoint() {
    return endpoint;
  }

  public void setEndpoint(String endpoint) {
    this.endpoint = endpoint;
  }

  public String getServiceName() {
    return serviceName;
  }

  public void setServiceName(String serviceName) {
    this.serviceName = serviceName;
  }

  public double getSampleRatio() {
    return sampleRatio;
  }

  public void setSampleRatio(double sampleRatio) {
    this.sampleRatio = sampleRatio;
  }

  public String getCaptureContent() {
    return captureContent;
  }

  public void setCaptureContent(String captureContent) {
    this.captureContent = captureContent;
  }
}
