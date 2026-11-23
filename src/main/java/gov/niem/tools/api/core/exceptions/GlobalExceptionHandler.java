package gov.niem.tools.api.core.exceptions;

import gov.niem.tools.api.db.exceptions.DatabaseKeyViolationException;
import gov.niem.tools.api.db.exceptions.EntityNotFoundException;
import gov.niem.tools.api.db.exceptions.EntityNotUniqueException;
import gov.niem.tools.api.db.exceptions.FieldNotFoundException;

import jakarta.servlet.http.HttpServletRequest;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import lombok.extern.log4j.Log4j2;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Adds a response header for exceptions.
 */
@ControllerAdvice
@Log4j2
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  @ExceptionHandler(value = {
    Exception.class,
    BadRequestException.class,
    NoContentException.class,
    DatabaseKeyViolationException.class,
    EntityNotFoundException.class,
    EntityNotUniqueException.class,
    FieldNotFoundException.class
  })
  protected ResponseEntity<Object> handleGenericException(Exception exception, WebRequest request) {

    String requestId = getRequestId(request);
    HttpStatus status;
    String exceptionClassName = exception.getClass().getName();

    // Set http status code for custom application exceptions
    if (exceptionClassName.contains("gov.niem.tools.api.db.exceptions")) {
      status = HttpStatus.UNPROCESSABLE_CONTENT;
    }
    else if (exceptionClassName.contains("BadRequestException")) {
      status = HttpStatus.BAD_REQUEST;
    }
    else if (exceptionClassName.contains("NoContentException")) {
      status = HttpStatus.NO_CONTENT;
    }
    else if (exception instanceof ResponseStatusException responseStatusException) {
      status = HttpStatus.valueOf(responseStatusException.getStatusCode().value());
    }
    else {
      status = HttpStatus.INTERNAL_SERVER_ERROR;
    }

    logException(exception, request, requestId, status);

    // Add headers for error message and request correlation.
    HttpHeaders headers = new HttpHeaders();
    headers.add("X-Error-Message", getExceptionMessage(exception));
    headers.add("X-Request-ID", requestId);
    headers.add("Content-Type", MediaType.APPLICATION_PROBLEM_JSON_VALUE);

    Map<String, Object> error = new LinkedHashMap<>();
    error.put("timestamp", new Timestamp(System.currentTimeMillis()).toString());
    error.put("status", status.value());
    error.put("title", status.getReasonPhrase());  // or key "error"
    error.put("detail", getExceptionMessage(exception) // or key "message"
        .replaceAll("\"", "")
        .replaceAll("400 BAD_REQUEST ", ""));
    error.put("instance", request.getDescription(false).replace("uri=", ""));  // or key "path"
    error.put("requestId", requestId);

    return handleExceptionInternal(exception, error, headers, status, request);

  }

  /**
   * Logs the exception with enough request context to locate the failed operation without logging
   * request bodies or authorization headers.
   *
   * @param exception exception raised while processing the request
   * @param request Spring request context
   * @param requestId identifier returned to the client for log correlation
   * @param status HTTP status that will be returned to the client
   */
  private void logException(
      Exception exception, WebRequest request, String requestId, HttpStatus status) {
    HttpServletRequest servletRequest = getServletRequest(request);
    String method = servletRequest == null ? "unknown" : servletRequest.getMethod();
    String uri = servletRequest == null
        ? request.getDescription(false).replace("uri=", "")
        : servletRequest.getRequestURI();
    String remoteAddress = servletRequest == null ? "unknown" : servletRequest.getRemoteAddr();
    Object queryParameters = servletRequest == null
        ? "unknown" : servletRequest.getParameterMap().keySet();
    String message = getExceptionMessage(exception);

    if (exception instanceof RuntimeException && message.isBlank()) {
      message = exception.getClass().getSimpleName();
    }

    if (status.is5xxServerError()) {
      log.error("Request failed: requestId={}, method={}, uri={}, queryParameters={}, "
          + "remoteAddress={}, exception={}, message={}", requestId, method, uri,
          queryParameters, remoteAddress, exception.getClass().getName(), message, exception);
    }
    else {
      log.warn("Request failed: requestId={}, method={}, uri={}, queryParameters={}, "
          + "remoteAddress={}, exception={}, message={}", requestId, method, uri,
          queryParameters, remoteAddress, exception.getClass().getName(), message);
    }
  }

  /**
   * Gets a client-supplied request identifier when it is safe to echo, or creates one otherwise.
   *
   * @param request Spring request context
   * @return request identifier for response and log correlation
   */
  private String getRequestId(WebRequest request) {
    HttpServletRequest servletRequest = getServletRequest(request);
    String requestId = servletRequest == null ? null : servletRequest.getHeader("X-Request-ID");
    if (requestId != null && requestId.matches("[A-Za-z0-9._-]{1,100}")) {
      return requestId;
    }
    return UUID.randomUUID().toString();
  }

  /**
   * Extracts the servlet request when the exception was raised during an HTTP request.
   *
   * @param request Spring request context
   * @return servlet request, or {@code null} for a non-servlet request
   */
  private HttpServletRequest getServletRequest(WebRequest request) {
    if (request instanceof ServletWebRequest servletWebRequest) {
      return servletWebRequest.getRequest();
    }
    return null;
  }

  /**
   * Returns a null-safe exception message for logs and problem responses.
   *
   * @param exception exception whose message should be read
   * @return exception message, or an empty string when absent
   */
  private String getExceptionMessage(Exception exception) {
    return exception.getMessage() == null ? "" : exception.getMessage();
  }

}
