package com.etude.server.common;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class EndpointValidatorTest {

  @Test
  void acceptsPublicHttpsUrls() {
    assertDoesNotThrow(() -> EndpointValidator.requirePublicHttpsUrl("https://api.openai.com"));
    assertDoesNotThrow(
        () -> EndpointValidator.requirePublicHttpsUrl("https://api.xiaomimimo.com/v1"));
  }

  @Test
  void rejectsHttpAndPrivateOrLoopbackHosts() {
    assertRejected("http://api.openai.com");
    assertRejected("https://localhost:8443");
    assertRejected("https://127.0.0.1:8443");
    assertRejected("https://169.254.169.254/latest/meta-data");
    assertRejected("https://10.0.0.1/v1");
    assertRejected("https://192.168.1.10/v1");
    assertRejected("https://172.16.0.5/v1");
    assertRejected("https://user:pass@api.openai.com");
  }

  private static void assertRejected(String url) {
    BusinessException ex =
        assertThrows(
            BusinessException.class, () -> EndpointValidator.requirePublicHttpsUrl(url));
    assertEquals(ErrorCodes.BAD_REQUEST, ex.getCode());
    assertEquals(400, ex.getHttpStatus());
  }
}
