
package gov.niem.tools.api.core.cache;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.filter.ShallowEtagHeaderFilter;

/**
 * Generates ETags and supports conditional requests for read-only GET responses.
 */
public class ReadOnlyEtagHeaderFilter extends ShallowEtagHeaderFilter {

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) throws ServletException {
    if (super.shouldNotFilter(request) || !"GET".equalsIgnoreCase(request.getMethod())) {
      return true;
    }

    String contextPath = request.getContextPath();
    String requestPath = request.getRequestURI().substring(contextPath.length());
    return "/search/index".equals(requestPath);
  }
}
