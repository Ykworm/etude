package com.etude.server.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.etude.server.common.Result;
import com.etude.server.observability.ApmProperties;
import com.etude.server.observability.TracingService;
import com.etude.server.vo.TraceCheckVO;
import org.junit.jupiter.api.Test;

class DevTraceCheckControllerTest {

  @Test
  void returnsResultEnvelopeWithDisabledState() {
    TracingService service = new TracingService(new ApmProperties());
    DevTraceCheckController controller = new DevTraceCheckController(service);

    Result<TraceCheckVO> result = controller.traceCheck();

    assertEquals("0", result.getCode());
    assertEquals("ok", result.getMessage());
    assertNotNull(result.getData());
    assertFalse(result.getData().enabled());
    assertFalse(result.getData().exported());
    assertEquals("disabled", result.getData().detail());
    service.close();
  }
}
