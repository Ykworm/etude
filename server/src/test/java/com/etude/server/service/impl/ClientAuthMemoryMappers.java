package com.etude.server.service.impl;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.etude.server.entity.ClientAccessTokenDO;
import com.etude.server.entity.ClientAuthCodeDO;
import com.etude.server.entity.ClientDeviceDO;
import com.etude.server.entity.ClientRefreshTokenDO;
import com.etude.server.mapper.ClientAccessTokenMapper;
import com.etude.server.mapper.ClientAuthCodeMapper;
import com.etude.server.mapper.ClientDeviceMapper;
import com.etude.server.mapper.ClientRefreshTokenMapper;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 客户端登录单测用的内存 Mapper，行为对齐落库后的按主键读写。 */
final class ClientAuthMemoryMappers {

  final Map<String, ClientDeviceDO> devices = new ConcurrentHashMap<>();
  final Map<String, ClientAuthCodeDO> codes = new ConcurrentHashMap<>();
  final Map<String, ClientAccessTokenDO> accessTokens = new ConcurrentHashMap<>();
  final Map<String, ClientRefreshTokenDO> refreshTokens = new ConcurrentHashMap<>();

  ClientDeviceMapper deviceMapper() {
    ClientDeviceMapper mapper = mock(ClientDeviceMapper.class);
    when(mapper.selectById(any())).thenAnswer(inv -> copyDevice(devices.get(inv.getArgument(0))));
    when(mapper.insert(any(ClientDeviceDO.class)))
        .thenAnswer(
            inv -> {
              ClientDeviceDO row = copyDevice(inv.getArgument(0));
              devices.put(row.getDeviceId(), row);
              return 1;
            });
    when(mapper.updateById(any(ClientDeviceDO.class)))
        .thenAnswer(
            inv -> {
              ClientDeviceDO row = copyDevice(inv.getArgument(0));
              devices.put(row.getDeviceId(), row);
              return 1;
            });
    when(mapper.disableByMemberId(any(), any()))
        .thenAnswer(
            inv -> {
              String memberId = inv.getArgument(0);
              String status = inv.getArgument(1);
              int updated = 0;
              for (ClientDeviceDO row : devices.values()) {
                if (memberId.equals(row.getMemberId())) {
                  row.setStatus(status);
                  updated++;
                }
              }
              return updated;
            });
    when(mapper.markPlaintextPendingByMemberId(any()))
        .thenAnswer(
            inv -> {
              String memberId = inv.getArgument(0);
              int updated = 0;
              for (ClientDeviceDO row : devices.values()) {
                if (memberId.equals(row.getMemberId())) {
                  row.setVkPlaintextPending(true);
                  updated++;
                }
              }
              return updated;
            });
    return mapper;
  }

  ClientAuthCodeMapper authCodeMapper() {
    ClientAuthCodeMapper mapper = mock(ClientAuthCodeMapper.class);
    when(mapper.selectById(any())).thenAnswer(inv -> copyCode(codes.get(inv.getArgument(0))));
    when(mapper.insert(any(ClientAuthCodeDO.class)))
        .thenAnswer(
            inv -> {
              ClientAuthCodeDO row = copyCode(inv.getArgument(0));
              codes.put(row.getCodeHash(), row);
              return 1;
            });
    when(mapper.deleteById(any(java.io.Serializable.class)))
        .thenAnswer(inv -> codes.remove(inv.getArgument(0)) == null ? 0 : 1);
    when(mapper.deleteExpired(any()))
        .thenAnswer(
            inv -> {
              OffsetDateTime now = inv.getArgument(0);
              int before = codes.size();
              codes.entrySet().removeIf(entry -> !entry.getValue().getExpiresAt().isAfter(now));
              return before - codes.size();
            });
    return mapper;
  }

  ClientAccessTokenMapper accessTokenMapper() {
    ClientAccessTokenMapper mapper = mock(ClientAccessTokenMapper.class);
    when(mapper.selectById(any())).thenAnswer(inv -> copyAccess(accessTokens.get(inv.getArgument(0))));
    when(mapper.insert(any(ClientAccessTokenDO.class)))
        .thenAnswer(
            inv -> {
              ClientAccessTokenDO row = copyAccess(inv.getArgument(0));
              accessTokens.put(row.getTokenHash(), row);
              return 1;
            });
    when(mapper.deleteById(any(java.io.Serializable.class)))
        .thenAnswer(inv -> accessTokens.remove(inv.getArgument(0)) == null ? 0 : 1);
    when(mapper.deleteByMemberId(any()))
        .thenAnswer(
            inv -> {
              String memberId = inv.getArgument(0);
              int before = accessTokens.size();
              accessTokens.entrySet().removeIf(entry -> memberId.equals(entry.getValue().getMemberId()));
              return before - accessTokens.size();
            });
    when(mapper.deleteByDeviceId(any()))
        .thenAnswer(
            inv -> {
              String deviceId = inv.getArgument(0);
              int before = accessTokens.size();
              accessTokens.entrySet().removeIf(entry -> deviceId.equals(entry.getValue().getDeviceId()));
              return before - accessTokens.size();
            });
    when(mapper.deleteExpired(any()))
        .thenAnswer(
            inv -> {
              OffsetDateTime now = inv.getArgument(0);
              int before = accessTokens.size();
              accessTokens
                  .entrySet()
                  .removeIf(entry -> !entry.getValue().getExpiresAt().isAfter(now));
              return before - accessTokens.size();
            });
    return mapper;
  }

  ClientRefreshTokenMapper refreshTokenMapper() {
    ClientRefreshTokenMapper mapper = mock(ClientRefreshTokenMapper.class);
    when(mapper.selectById(any())).thenAnswer(inv -> copyRefresh(refreshTokens.get(inv.getArgument(0))));
    when(mapper.insert(any(ClientRefreshTokenDO.class)))
        .thenAnswer(
            inv -> {
              ClientRefreshTokenDO row = copyRefresh(inv.getArgument(0));
              refreshTokens.put(row.getTokenHash(), row);
              return 1;
            });
    when(mapper.deleteById(any(java.io.Serializable.class)))
        .thenAnswer(inv -> refreshTokens.remove(inv.getArgument(0)) == null ? 0 : 1);
    when(mapper.deleteByMemberId(any()))
        .thenAnswer(
            inv -> {
              String memberId = inv.getArgument(0);
              int before = refreshTokens.size();
              refreshTokens
                  .entrySet()
                  .removeIf(entry -> memberId.equals(entry.getValue().getMemberId()));
              return before - refreshTokens.size();
            });
    when(mapper.deleteByDeviceId(any()))
        .thenAnswer(
            inv -> {
              String deviceId = inv.getArgument(0);
              int before = refreshTokens.size();
              refreshTokens
                  .entrySet()
                  .removeIf(entry -> deviceId.equals(entry.getValue().getDeviceId()));
              return before - refreshTokens.size();
            });
    when(mapper.deleteExpired(any()))
        .thenAnswer(
            inv -> {
              OffsetDateTime now = inv.getArgument(0);
              int before = refreshTokens.size();
              refreshTokens
                  .entrySet()
                  .removeIf(entry -> !entry.getValue().getExpiresAt().isAfter(now));
              return before - refreshTokens.size();
            });
    return mapper;
  }

  private static ClientDeviceDO copyDevice(ClientDeviceDO source) {
    if (source == null) {
      return null;
    }
    ClientDeviceDO row = new ClientDeviceDO();
    row.setDeviceId(source.getDeviceId());
    row.setMemberId(source.getMemberId());
    row.setTenantId(source.getTenantId());
    row.setPlatform(source.getPlatform());
    row.setStatus(source.getStatus());
    row.setVkPlaintextPending(source.getVkPlaintextPending());
    row.setVkDeliveredRotatedAt(source.getVkDeliveredRotatedAt());
    row.setCreatedAt(source.getCreatedAt());
    row.setLastSeenAt(source.getLastSeenAt());
    return row;
  }

  private static ClientAuthCodeDO copyCode(ClientAuthCodeDO source) {
    if (source == null) {
      return null;
    }
    ClientAuthCodeDO row = new ClientAuthCodeDO();
    row.setCodeHash(source.getCodeHash());
    row.setMemberId(source.getMemberId());
    row.setTenantId(source.getTenantId());
    row.setDeviceId(source.getDeviceId());
    row.setRedirectUri(source.getRedirectUri());
    row.setCodeChallenge(source.getCodeChallenge());
    row.setExpiresAt(source.getExpiresAt());
    return row;
  }

  private static ClientAccessTokenDO copyAccess(ClientAccessTokenDO source) {
    if (source == null) {
      return null;
    }
    ClientAccessTokenDO row = new ClientAccessTokenDO();
    row.setTokenHash(source.getTokenHash());
    row.setMemberId(source.getMemberId());
    row.setTenantId(source.getTenantId());
    row.setDeviceId(source.getDeviceId());
    row.setExpiresAt(source.getExpiresAt());
    return row;
  }

  private static ClientRefreshTokenDO copyRefresh(ClientRefreshTokenDO source) {
    if (source == null) {
      return null;
    }
    ClientRefreshTokenDO row = new ClientRefreshTokenDO();
    row.setTokenHash(source.getTokenHash());
    row.setMemberId(source.getMemberId());
    row.setTenantId(source.getTenantId());
    row.setDeviceId(source.getDeviceId());
    row.setAccessTokenHash(source.getAccessTokenHash());
    row.setExpiresAt(source.getExpiresAt());
    return row;
  }
}
