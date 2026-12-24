package com.tako.server.web;

import com.tako.server.store.Store;
import java.util.LinkedHashMap;
import java.util.Map;

/** 把库里的记录拼成接口响应里的对象（字段名按实施文档 §5.2 / §5.7 的响应约定）。 */
public final class Views {

  private Views() {}

  public static Map<String, Object> lock(Store.Lock lock) {
    if (lock == null) {
      return null;
    }
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("holderType", lock.holderType());
    m.put("holderId", lock.holderId());
    m.put("holderName", lock.holderName());
    m.put("taskId", lock.taskId());
    m.put("lockedAt", lock.lockedAt());
    return m;
  }

  public static Map<String, Object> lockResponse(String documentId, Store.Lock lock) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", documentId);
    m.put("lock", lock(lock));
    return m;
  }
}
