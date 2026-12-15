
package gov.niem.tools.api.validation.xml;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import org.xml.sax.SAXParseException;

/**
 * Verifies that malformed parser diagnostics remain reportable when no system ID is supplied.
 */
public class XmlErrorHandlerTest {

  /**
   * Records an error without throwing a secondary null-system-ID exception.
   */
  @org.junit.jupiter.api.Test
  public void handlesMissingSystemId() throws Exception {
    Path xmlPath = Files.createTempFile("validation-error-handler-", ".xml");
    try {
      Files.writeString(xmlPath, "<root/>\n");
      gov.niem.tools.api.validation.Test test =
          new gov.niem.tools.api.validation.Test("validate-xml");
      XmlErrorHandler handler = new XmlErrorHandler(new File[] {xmlPath.toFile()},
          new XmlNodeMap(), test);

      handler.error(new SAXParseException("malformed input", null, null, 1, 1));

      gov.niem.tools.api.validation.TestResult result = test.results.get(0);
      assertEquals(XmlValidationUtils.getRelativePath(xmlPath.toFile().getCanonicalPath()),
          result.location);
      assertEquals(gov.niem.tools.api.validation.TestResult.Status.error, result.status);
      assertEquals("", result.comment);
    }
    finally {
      Files.deleteIfExists(xmlPath);
    }
  }

  /**
   * Normalizes parser diagnostics that do not provide a message.
   */
  @org.junit.jupiter.api.Test
  public void handlesMissingMessage() throws Exception {
    Path xmlPath = Files.createTempFile("validation-error-handler-", ".xml");
    try {
      Files.writeString(xmlPath, "<root/>\n");
      gov.niem.tools.api.validation.Test test =
          new gov.niem.tools.api.validation.Test("validate-xml");
      XmlErrorHandler handler = new XmlErrorHandler(new File[] {xmlPath.toFile()},
          new XmlNodeMap(), test);

      handler.error(new SAXParseException(null, null, null, 1, 1));

      gov.niem.tools.api.validation.TestResult result = test.results.get(0);
      assertEquals("", result.message);
      assertEquals("", result.comment);
    }
    finally {
      Files.deleteIfExists(xmlPath);
    }
  }

  /**
   * Does not append duplicate success rows when XML validation is finalized twice.
   */
  @org.junit.jupiter.api.Test
  public void finalizesOnlyOnce() throws Exception {
    Path xmlPath = Files.createTempFile("validation-error-handler-", ".xml");
    try {
      Files.writeString(xmlPath, "<root/>\n");
      gov.niem.tools.api.validation.Test test =
          new gov.niem.tools.api.validation.Test("validate-xml");
      XmlErrorHandler handler = new XmlErrorHandler(new File[] {xmlPath.toFile()},
          new XmlNodeMap(), test);

      handler.endTest();
      float runtime = test.runtime;
      handler.endTest();

      assertEquals(1, test.results.size());
      assertEquals(runtime, test.runtime, 0.0001F);
    }
    finally {
      Files.deleteIfExists(xmlPath);
    }
  }

  /**
   * Reopens a successful validation when a diagnostic arrives after finalization.
   */
  @org.junit.jupiter.api.Test
  public void reopensForLateDiagnostic() throws Exception {
    Path xmlPath = Files.createTempFile("validation-error-handler-", ".xml");
    try {
      Files.writeString(xmlPath, "<root/>\n");
      gov.niem.tools.api.validation.Test test =
          new gov.niem.tools.api.validation.Test("validate-xml");
      XmlErrorHandler handler = new XmlErrorHandler(new File[] {xmlPath.toFile()},
          new XmlNodeMap(), test);

      handler.endTest();
      handler.error(new SAXParseException("late diagnostic", null, null, 1, 1));
      handler.endTest();

      assertEquals(1, test.results.size());
      assertEquals(gov.niem.tools.api.validation.TestResult.Status.error,
          test.results.get(0).status);
      assertEquals(gov.niem.tools.api.validation.TestResult.Status.error, test.status);
    }
    finally {
      Files.deleteIfExists(xmlPath);
    }
  }

  /**
   * Normalizes SAX's unknown line and column sentinel values.
   */
  @org.junit.jupiter.api.Test
  public void handlesUnknownSourcePosition() throws Exception {
    Path xmlPath = Files.createTempFile("validation-error-handler-", ".xml");
    try {
      Files.writeString(xmlPath, "<root/>\n");
      gov.niem.tools.api.validation.Test test =
          new gov.niem.tools.api.validation.Test("validate-xml");
      XmlErrorHandler handler = new XmlErrorHandler(new File[] {xmlPath.toFile()},
          new XmlNodeMap(), test);

      handler.error(new SAXParseException("unknown position", null, null, -1, -1));

      gov.niem.tools.api.validation.TestResult result = test.results.get(0);
      assertEquals("n/a", result.line);
      assertEquals("n/a", result.column);
    }
    finally {
      Files.deleteIfExists(xmlPath);
    }
  }

  /**
   * Applies the unknown-position contract through the shared result setters.
   */
  @org.junit.jupiter.api.Test
  public void normalizesNegativeResultPositions() {
    gov.niem.tools.api.validation.TestResult result =
        new gov.niem.tools.api.validation.TestResult("validate-xml");

    result.setLine(-1);
    result.setColumn(-1);

    assertEquals("n/a", result.line);
    assertEquals("n/a", result.column);
  }

  /**
   * Normalizes negative coordinates supplied through string setters.
   */
  @org.junit.jupiter.api.Test
  public void normalizesStringNegativeResultPositions() {
    gov.niem.tools.api.validation.TestResult result =
        new gov.niem.tools.api.validation.TestResult("validate-xml");

    result.setLine(" -1 ");
    result.setColumn("-2");

    assertEquals("n/a", result.line);
    assertEquals("n/a", result.column);
  }
}
