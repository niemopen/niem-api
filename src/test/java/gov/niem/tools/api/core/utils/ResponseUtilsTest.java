
package gov.niem.tools.api.core.utils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

/**
 * Verifies safe download response headers.
 */
public class ResponseUtilsTest {

  @Test
  public void encodesSafeAttachmentFilename() {
    ResponseEntity<byte[]> response = ResponseUtils.getResponseFile(
        new byte[0], "../baseline\r\n-report.csv");

    String contentDisposition = response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION);

    assertTrue(contentDisposition.startsWith("attachment;"));
    assertTrue(contentDisposition.contains("baseline"));
    assertTrue(contentDisposition.contains("report.csv"));
    assertFalse(contentDisposition.contains("../"));
    assertFalse(contentDisposition.contains("\r"));
    assertFalse(contentDisposition.contains("\n"));
  }
}
