package com.etude.server.service.impl;

import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.DateTimes;
import com.etude.server.common.ErrorCodes;
import com.etude.server.entity.MemberRow;
import com.etude.server.mapper.MemberMapper;
import com.etude.server.service.GatewayService;
import com.etude.server.service.TenantGuardService;
import com.etude.server.service.VirtualKeyAdminService;
import com.etude.server.service.VirtualKeyEnsureService;
import com.etude.server.vo.PageVO;
import com.etude.server.vo.VirtualKeyItemVO;
import com.etude.server.vo.VirtualKeyListVO;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 列出本企业成员虚拟 Key，明文从网关现读。 */
@Service
public class VirtualKeyAdminServiceImpl implements VirtualKeyAdminService {

  private final TenantGuardService guard;
  private final MemberMapper memberMapper;
  private final VirtualKeyEnsureService ensureService;
  private final GatewayService gatewayService;

  public VirtualKeyAdminServiceImpl(
      TenantGuardService guard,
      MemberMapper memberMapper,
      VirtualKeyEnsureService ensureService,
      GatewayService gatewayService) {
    this.guard = guard;
    this.memberMapper = memberMapper;
    this.ensureService = ensureService;
    this.gatewayService = gatewayService;
  }

  /** 先补齐本企业成员网关虚拟 Key，再分页返回虚拟 Key 列表（已开通返回明文）。 */
  @Override
  public VirtualKeyListVO list(String tenantId, String q, Integer page, Integer pageSize) {
    guard.requireConsoleAdmin(tenantId);
    guard.requireTenant(tenantId);
    ensureService.ensureTenant(tenantId);
    int pageNo = pageOf(page);
    int size = pageSizeOf(pageSize);
    String query = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
    Map<String, GatewayService.GatewayVirtualKey> byId = new HashMap<>();
    Map<String, GatewayService.GatewayVirtualKey> byName = new HashMap<>();
    for (GatewayService.GatewayVirtualKey key : gatewayService.listVirtualKeys()) {
      if (key.id() != null && !key.id().isBlank()) {
        byId.put(key.id(), key);
      }
      if (key.name() != null && !key.name().isBlank()) {
        byName.put(key.name(), key);
      }
    }
    List<MemberRow> rows =
        memberMapper.listRows(
            tenantId, null, null, null, null, BizConstants.SORT_NAME, BizConstants.ORDER_ASC, 1000, 0);
    List<VirtualKeyItemVO> matched = new ArrayList<>();
    for (MemberRow row : rows) {
      if (!query.isEmpty() && !matches(row, query)) {
        continue;
      }
      matched.add(toItem(row, byId, byName));
    }
    int from = Math.min((pageNo - 1) * size, matched.size());
    int to = Math.min(from + size, matched.size());
    return new VirtualKeyListVO(
        matched.subList(from, to), new PageVO(pageNo, size, matched.size()));
  }

  /** 组装单条成员虚拟 Key 展示对象，仅已开通状态带回网关明文。 */
  private static VirtualKeyItemVO toItem(
      MemberRow row,
      Map<String, GatewayService.GatewayVirtualKey> byId,
      Map<String, GatewayService.GatewayVirtualKey> byName) {
    GatewayService.GatewayVirtualKey gateway = null;
    if (row.getVkGatewayId() != null && !row.getVkGatewayId().isBlank()) {
      gateway = byId.get(row.getVkGatewayId());
    }
    if (gateway == null && row.getVkName() != null) {
      gateway = byName.get(row.getVkName());
    }
    String status =
        row.getVkStatus() == null || row.getVkStatus().isBlank()
            ? BizConstants.VK_STATUS_DISABLED
            : row.getVkStatus();
    String value = null;
    if (gateway != null
        && BizConstants.VK_STATUS_ACTIVE.equals(status)
        && gateway.value() != null
        && !gateway.value().isBlank()) {
      value = gateway.value();
    }
    return new VirtualKeyItemVO(
        row.getId(),
        row.getName(),
        row.getAccount(),
        row.getDeptId(),
        row.getDeptName(),
        row.getVkName(),
        status,
        value,
        DateTimes.formatDate(row.getVkCreatedAt()),
        DateTimes.formatDate(row.getVkExpiresAt()),
        DateTimes.formatDate(row.getVkRotatedAt()));
  }

  private static boolean matches(MemberRow row, String query) {
    return contains(row.getName(), query)
        || contains(row.getAccount(), query)
        || contains(row.getVkName(), query);
  }

  private static boolean contains(String value, String query) {
    return value != null && value.toLowerCase(Locale.ROOT).contains(query);
  }

  private static int pageOf(Integer page) {
    if (page == null) {
      return BizConstants.DEFAULT_PAGE;
    }
    if (page < 1) {
      throw new BusinessException(
          ErrorCodes.BAD_REQUEST, 400, "page 必须大于 0", Map.of("field", "page"));
    }
    return page;
  }

  private static int pageSizeOf(Integer pageSize) {
    if (pageSize == null) {
      return BizConstants.DEFAULT_PAGE_SIZE;
    }
    if (pageSize < 1 || pageSize > BizConstants.MAX_PAGE_SIZE) {
      throw new BusinessException(
          ErrorCodes.BAD_REQUEST, 400, "pageSize 超出范围", Map.of("field", "pageSize"));
    }
    return pageSize;
  }
}
