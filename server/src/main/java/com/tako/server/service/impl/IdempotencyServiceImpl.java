package com.tako.server.service.impl;

import com.tako.server.service.IdempotencyService;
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
      Object result = existing.result;
      @SuppressWarnings("unchecked")
      T cast = (T) result;
      return cast;
    }
    synchronized (this) {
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
  }

  private void pruneIfNeeded(long now) {
    if (store.size() < PRUNE_THRESHOLD) {
      return;
    }
    store.entrySet().removeIf(entry -> entry.getValue().expiresAt <= now);
  }

  private record Entry(long expiresAt, Object result) {}
}
