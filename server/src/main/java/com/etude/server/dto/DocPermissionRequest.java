package com.etude.server.dto;

/** 文档服务回调网站时的权限判定请求。 */
public class DocPermissionRequest {

  private String token;
  private String documentId;
  private String serviceCredential;

  public String getToken() {
    return token;
  }

  public void setToken(String token) {
    this.token = token;
  }

  public String getDocumentId() {
    return documentId;
  }

  public void setDocumentId(String documentId) {
    this.documentId = documentId;
  }

  public String getServiceCredential() {
    return serviceCredential;
  }

  public void setServiceCredential(String serviceCredential) {
    this.serviceCredential = serviceCredential;
  }
}
