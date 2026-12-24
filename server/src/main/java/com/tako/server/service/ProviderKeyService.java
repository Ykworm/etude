package com.tako.server.service;

import com.tako.server.dto.ProviderKeyCreateRequest;
import com.tako.server.dto.ProviderKeyDiscoverRequest;
import com.tako.server.dto.ProviderKeyStatusRequest;
import com.tako.server.dto.ProviderKeyUpdateRequest;
import com.tako.server.vo.ModelListVO;
import com.tako.server.vo.ProviderModelDiscoverVO;
import com.tako.server.vo.ProviderKeyDeletedVO;
import com.tako.server.vo.ProviderKeyListVO;
import com.tako.server.vo.ProviderKeyVO;

/** 企业控制台的供应商密钥与可用模型。 */
public interface ProviderKeyService {

  ProviderKeyListVO listKeys(
      String tenantId, String q, String provider, Boolean enabled, Integer page, Integer pageSize);

  ProviderKeyVO createKey(String tenantId, ProviderKeyCreateRequest request, String idempotencyKey);

  ProviderModelDiscoverVO discoverModels(String tenantId, ProviderKeyDiscoverRequest request);

  ProviderKeyVO updateKey(String tenantId, String keyId, ProviderKeyUpdateRequest request);

  ProviderKeyVO updateStatus(String tenantId, String keyId, ProviderKeyStatusRequest request);

  ProviderKeyDeletedVO deleteKey(String tenantId, String keyId);

  ModelListVO listModels(String tenantId, String q, Integer page, Integer pageSize);
}
