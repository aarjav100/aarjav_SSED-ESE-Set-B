package edu.lab.food;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * TEST-ONLY endpoints for controlled latency-alert and 5xx-panel demonstrations.
 * Disabled by default; enable only in demo/lab environments via ENABLE_TEST_ENDPOINTS=true.
 */
@RestController
@RequestMapping("/api/test")
public class TestController {

  private final boolean enabled;

  public TestController(@Value("${ENABLE_TEST_ENDPOINTS:false}") boolean enabled) {
    this.enabled = enabled;
  }

  /** TEST-ONLY: Simulates slow response to trigger latency alerts. */
  @GetMapping("/slow")
  public ResponseEntity<Map<String, Object>> slow(
      @RequestParam(defaultValue = "1500") long delayMs) throws InterruptedException {
    if (!enabled) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
    }
    long boundedDelay = Math.min(Math.max(delayMs, 0), 30000);
    Thread.sleep(boundedDelay);
    return ResponseEntity.ok(Map.of("status", "ok", "delayMs", boundedDelay));
  }

  /** TEST-ONLY: Simulates an HTTP 500 error for 5xx monitoring panel verification. */
  @GetMapping("/error")
  public ResponseEntity<Map<String, String>> error() {
    if (!enabled) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
    }
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(Map.of("error", "Simulated 500 error (test-only)"));
  }
}
