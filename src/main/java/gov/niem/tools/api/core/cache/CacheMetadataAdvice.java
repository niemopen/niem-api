
package gov.niem.tools.api.core.cache;

import java.time.Instant;
import org.springframework.core.MethodParameter;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * Adds optional cache metadata to read-only API responses.
 */
@ControllerAdvice
public class CacheMetadataAdvice implements ResponseBodyAdvice<Object> {

  @Override
  public boolean supports(MethodParameter returnType,
      Class<? extends HttpMessageConverter<?>> converterType) {
    return true;
  }

  @Override
  public Object beforeBodyWrite(Object body, MethodParameter returnType,
      MediaType selectedContentType,
      Class<? extends HttpMessageConverter<?>> selectedConverterType, ServerHttpRequest request,
      ServerHttpResponse response) {
    if (!HttpMethod.GET.equals(request.getMethod())) {
      return body;
    }

    CacheContext context = CacheMetadata.contextOf(body);
    response.getHeaders().set(CacheMetadata.CACHE_CONTEXT_HEADER, context.toString());

    if (context != CacheContext.UNKNOWN) {
      // Keep content available for storage, but require revalidation until lifecycle TTLs exist.
      response.getHeaders().setCacheControl(CacheControl.noCache());
    }

    Instant lastModified = CacheMetadata.lastModifiedOf(body);
    if (lastModified != null) {
      response.getHeaders().setLastModified(lastModified.toEpochMilli());
    }
    return body;
  }
}
