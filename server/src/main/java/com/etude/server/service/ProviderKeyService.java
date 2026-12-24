package com.etude.server.service;

import com.etude.server.dto.ProviderKeyCreateRequest;
import com.etude.server.dto.ProviderKeyDiscoverRequest;
import com.etude.server.dto.ProviderKeyStatusRequest;
import com.etude.server.dto.ProviderKeyUpdateRequest;
import com.etude.server.vo.ModelListVO;
import com.etude.server.vo.ModelVO;
import com.etude.server.vo.ProviderModelDiscoverVO;
import com.etude.server.vo.ProviderKeyDeletedVO;
import com.etude.server.vo.ProviderKeyListVO;
import com.etude.server.vo.ProviderKeyVO;
import java.util.List;

/** 企业控制台的供应商密钥与可用模型。 */
public interface ProviderKeyService {

  /** 分页查询本企业供应商密钥列表及可选供应商选项。 */
  ProviderKeyListVO listKeys(
      String tenantId, String q, String provider, Boolean enabled, Integer page, Integer pageSize);

  /** 新增供应商密钥：写网关、落归属表并同步成员虚拟 Key。 */
  ProviderKeyVO createKey(String tenantId, ProviderKeyCreateRequest request, String idempotencyKey);

  /** 使用传入 Key 或已保存 Key 向网关探测可用模型。 */
  ProviderModelDiscoverVO discoverModels(String tenantId, ProviderKeyDiscoverRequest request);

  /** 修改供应商密钥名称、Key 值、可用模型或启用状态。 */
  ProviderKeyVO updateKey(String tenantId, String keyId, ProviderKeyUpdateRequest request);

  /** 启用或停用供应商密钥并同步刷新本企业成员虚拟 Key。 */
  ProviderKeyVO updateStatus(String tenantId, String keyId, ProviderKeyStatusRequest request);

  /** 删除供应商密钥：先置删除中并切断成员访问，再删网关 Key 与归属行。 */
  ProviderKeyDeletedVO deleteKey(String tenantId, String keyId);

  /** 查询本企业启用密钥所覆盖的可用模型分页列表。 */
  ModelListVO listModels(String tenantId, String q, Integer page, Integer pageSize);

  /** 列出本企业启用密钥覆盖的全部可用模型，不做控制台管理员校验。 */
  List<ModelVO> listCoveredModels(String tenantId);
}
