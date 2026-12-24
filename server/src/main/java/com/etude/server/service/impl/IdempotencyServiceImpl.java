package com.etude.server.service.impl;

import com.etude.server.service.IdempotencyService;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;

@Service
public class IdempotencyServiceImpl implements IdempotencyService {

  private static final long TTL_MILLIS = TimeUnit.HOURS.toMillis(24);
  private static final int PRUNE_THRESHOLD = 512;

  private final Map<String, Entry> store = new ConcurrentHashMap<>();
  private final Map<String, Object> keyLocks = new ConcurrentHashMap<>();

  /** 按作用域和幂等键执行动作，命中未过期缓存时直接返回原结果（按 key 粒度加锁）。 */
  @Override
  public <T> T execute(String scope, String key, Supplier<T> action) {
    if (key == null || key.isBlank()) {
      return action.get();
    }
    long now = System.currentTimeMillis();
    pruneIfNeeded(now);
    String mapKey = scope + "::" + key.trim();
    Entry existing = store.get(mapKey);
    if (existing != null && existing.expiresAt > now) {
      @SuppressWarnings("unchecked")
      T cast = (T) existing.result;
      return cast;
    }
    Object lock = keyLocks.computeIfAbsent(mapKey, ignored -> new Object());
    try {
      synchronized (lock) {
        Entry again = store.get(mapKey);
        if (again != null && again.expiresAt > System.currentTimeMillis()) {
          @SuppressWarnings("unchecked")
          T cast = (T) again.result;
          return cast;
        }
        T result = action.get();
        store.put(mapKey, new Entry(System.currentTimeMillis() + TTL_MILLIS, result));
        return result;
      }
    } finally {
      keyLocks.remove(mapKey, lock);
    }
  }

  /** 存储条目超限时淘汰已过期的幂等记录。 */
  private void pruneIfNeeded(long now) {
    if (store.size() < PRUNE_THRESHOLD) {
      return;
    }
    store.entrySet().removeIf(entry -> entry.getValue().expiresAt <= now);
  }

  private record Entry(long expiresAt, Object result) {}
}
