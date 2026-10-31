
package gov.niem.tools.api.core.cache;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Verifies conditional GET support and the GET-only filter boundary.
 */
public class ReadOnlyEtagHeaderFilterTest {

  @Test
  public void generatesAndHonorsEtag() throws IOException, ServletException {
    ReadOnlyEtagHeaderFilter filter = new ReadOnlyEtagHeaderFilter();
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/version");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(request, response, responseWithBody("same body"));

    String etag = response.getHeader("ETag");
    assertNotNull(etag);
    assertEquals("same body", response.getContentAsString());

    MockHttpServletRequest conditionalRequest = new MockHttpServletRequest("GET", "/version");
    conditionalRequest.addHeader("If-None-Match", etag);
    MockHttpServletResponse conditionalResponse = new MockHttpServletResponse();
    filter.doFilter(conditionalRequest, conditionalResponse, responseWithBody("same body"));

    assertEquals(304, conditionalResponse.getStatus());
    assertEquals("", conditionalResponse.getContentAsString());
  }

  @Test
  public void doesNotFilterMaintenanceOrWriteRequests() throws IOException, ServletException {
    ReadOnlyEtagHeaderFilter filter = new ReadOnlyEtagHeaderFilter();
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(
        new MockHttpServletRequest("GET", "/search/index"), response, responseWithBody("index"));
    assertEquals(null, response.getHeader("ETag"));

    MockHttpServletResponse postResponse = new MockHttpServletResponse();
    filter.doFilter(
        new MockHttpServletRequest("POST", "/qa/runs"), postResponse, responseWithBody("report"));
    assertEquals(null, postResponse.getHeader("ETag"));
  }

  private MockFilterChain responseWithBody(String body) {
    return new MockFilterChain(new HttpServlet() {
      @Override
      protected void service(HttpServletRequest request, HttpServletResponse response)
          throws IOException {
        response.getWriter().write(body);
      }
    });
  }
}
