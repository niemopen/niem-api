
package gov.niem.tools.api.core.cache;

import gov.niem.tools.api.db.version.Version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Verifies header-only response decoration.
 */
public class CacheMetadataAdviceTest {

  @Test
  public void addsMetadataWithoutChangingBody() {
    Version version = new Version();
    version.setPublished(true);
    version.setLastModifiedDate(LocalDateTime.of(2026, 10, 2, 12, 0));
    CacheMetadataAdvice advice = new CacheMetadataAdvice();
    MockHttpServletRequest servletRequest = new MockHttpServletRequest("GET", "/version");
    MockHttpServletResponse servletResponse = new MockHttpServletResponse();
    ServletServerHttpRequest request = new ServletServerHttpRequest(servletRequest);
    ServletServerHttpResponse response = new ServletServerHttpResponse(servletResponse);

    Object result = advice.beforeBodyWrite(
        version, null, MediaType.APPLICATION_JSON, null, request, response);

    assertSame(version, result);
    assertEquals("published", servletResponse.getHeader(CacheMetadata.CACHE_CONTEXT_HEADER));
    assertEquals("no-cache", servletResponse.getHeader(HttpHeaders.CACHE_CONTROL));
    assertEquals(
        version.getLastModifiedDate().toInstant(java.time.ZoneOffset.UTC).toEpochMilli(),
        servletResponse.getDateHeader(HttpHeaders.LAST_MODIFIED));
  }

  @Test
  public void omitsFreshnessAndModificationMetadataWhenUnavailable() {
    CacheMetadataAdvice advice = new CacheMetadataAdvice();
    MockHttpServletRequest servletRequest = new MockHttpServletRequest("GET", "/version");
    MockHttpServletResponse servletResponse = new MockHttpServletResponse();
    ServletServerHttpRequest request = new ServletServerHttpRequest(servletRequest);
    ServletServerHttpResponse response = new ServletServerHttpResponse(servletResponse);

    advice.beforeBodyWrite(
        "application version", null, MediaType.TEXT_PLAIN, null, request, response);

    assertEquals("unknown", servletResponse.getHeader(CacheMetadata.CACHE_CONTEXT_HEADER));
    assertEquals(null, servletResponse.getHeader(HttpHeaders.CACHE_CONTROL));
    assertEquals(-1, servletResponse.getDateHeader(HttpHeaders.LAST_MODIFIED));
  }
}
