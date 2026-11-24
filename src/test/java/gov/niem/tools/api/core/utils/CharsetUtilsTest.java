
package gov.niem.tools.api.core.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

/**
 * Verifies UTF-8 handling for generated text and response bodies.
 */
public class CharsetUtilsTest {

  @Test
  public void capturesNonAsciiDiagnosticsAsUtf8() {
    String captured = AppUtils.captureLog(() -> System.out.print("café — 日本語"));

    assertEquals("café — 日本語", captured);
  }

  @Test
  public void encodesCsvResponseBodiesAsUtf8() {
    String csv = "message\n\"café — 日本語\"\n";
    ResponseEntity<byte[]> response = ResponseUtils.getResponseFileCsv(csv, "report.csv");

    assertEquals(csv, new String(response.getBody(), StandardCharsets.UTF_8));
    assertNotNull(response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION));
  }
}
