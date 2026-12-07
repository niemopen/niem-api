
package gov.niem.tools.api.validation.niem;

import gov.niem.tools.api.core.exceptions.BadRequestException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

/**
 * Verifies consistent client errors for empty and malformed validation uploads.
 */
public class NiemValidationUploadTest {

  private final NiemValidationService service = new NiemValidationService();

  /**
   * Rejects an empty message catalog upload before filename-based processing.
   */
  @Test
  public void rejectsEmptyMessageCatalogUpload() {
    MockMultipartFile input = new MockMultipartFile("file", "iepd-catalog.xml", "application/xml",
        new byte[0]);

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> service.validateMessageCatalog(input));
    assertEquals("Uploaded file must not be empty.", exception.getReason());
  }

  /**
   * Rejects malformed message-specification archives as bad uploads.
   */
  @Test
  public void rejectsMalformedMessageSpecificationArchive() {
    MockMultipartFile input = new MockMultipartFile("file", "message-specification.zip",
        "application/zip", "not a ZIP archive".getBytes());

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> service.validateMessageSpecification(input));
    assertTrue(exception.getReason().contains("ZIP archive"));
  }

  /**
   * Rejects an empty CMF upload before CMF parsing or version checks.
   */
  @Test
  public void rejectsEmptyCmfUpload() {
    MockMultipartFile input = new MockMultipartFile("file", "model.cmf.xml", "application/xml",
        new byte[0]);

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> service.validateCmf(input));
    assertEquals("Uploaded file must not be empty.", exception.getReason());
  }

  /**
   * Rejects an empty NDR upload before archive discovery.
   */
  @Test
  public void rejectsEmptyNdrUpload() {
    MockMultipartFile input = new MockMultipartFile("file", "schema.xsd", "application/xml",
        new byte[0]);

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> service.validateXsdWithNdr(input));
    assertEquals("Uploaded file must not be empty.", exception.getReason());
  }
}
