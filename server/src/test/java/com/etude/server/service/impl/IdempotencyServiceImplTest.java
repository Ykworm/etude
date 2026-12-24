package com.etude.server.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class IdempotencyServiceImplTest {

  private final IdempotencyServiceImpl service = new IdempotencyServiceImpl();

  @Test
  void cachesResultForSameScopeAndKey() {
    AtomicInteger counter = new AtomicInteger();
    String first = service.execute("scope-a", "k-1", () -> "v-" + counter.incrementAndGet());
    String second = service.execute("scope-a", "k-1", () -> "v-" + counter.incrementAndGet());
    String otherKey = service.execute("scope-a", "k-2", () -> "v-" + counter.incrementAndGet());

    assertEquals("v-1", first);
    assertEquals("v-1", second);
    assertEquals("v-2", otherKey);
    assertEquals(2, counter.get());
  }

  @Test
  void bypassesCacheWhenKeyIsBlank() {
    AtomicInteger counter = new AtomicInteger();
    assertEquals("v-1", service.execute("scope-a", " ", () -> "v-" + counter.incrementAndGet()));
    assertEquals("v-2", service.execute("scope-a", null, () -> "v-" + counter.incrementAndGet()));
  }

  @Test
  void differentKeysExecuteConcurrentlyWithoutBlockingEachOther() throws Exception {
    CountDownLatch firstEntered = new CountDownLatch(1);
    CountDownLatch releaseFirst = new CountDownLatch(1);
    try (var executor = Executors.newFixedThreadPool(2)) {
      Future<String> f1 =
          executor.submit(
              () ->
                  service.execute(
                      "scope-a",
                      "key-slow",
                      () -> {
                        firstEntered.countDown();
                        try {
                          releaseFirst.await(2, TimeUnit.SECONDS);
                        } catch (InterruptedException ignored) {
                          Thread.currentThread().interrupt();
                        }
                        return "slow";
                      }));
      assertTrue(firstEntered.await(1, TimeUnit.SECONDS));

      Future<String> f2 =
          executor.submit(() -> service.execute("scope-a", "key-fast", () -> "fast"));
      assertEquals("fast", f2.get(1, TimeUnit.SECONDS));

      releaseFirst.countDown();
      assertEquals("slow", f1.get(1, TimeUnit.SECONDS));
    }
  }
}
