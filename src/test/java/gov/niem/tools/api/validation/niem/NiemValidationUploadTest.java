
package gov.niem.tools.api.validation.niem;

import gov.niem.tools.api.core.exceptions.BadRequestException;
import gov.niem.tools.api.validation.TestResult;
import gov.niem.tools.api.validation.niem.ndr.NdrValidationService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.xml.sax.SAXException;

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
   * Classifies unexpected message-catalog failures as client input errors.
   */
  @Test
  public void rejectsUnexpectedMessageCatalogFailure() {
    NiemValidationService failingService = new NiemValidationService() {
      @Override
      public gov.niem.tools.api.validation.Test validateMessageCatalog(java.io.File file)
          throws SAXException, IOException, URISyntaxException {
        throw new IOException("catalog resource unavailable");
      }
    };
    MockMultipartFile input = new MockMultipartFile("file", "iepd-catalog.xml",
        "application/xml", "<catalog/>".getBytes());

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> failingService.validateMessageCatalog(input));
    assertEquals("Unable to validate message catalog: catalog resource unavailable",
        exception.getReason());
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
   * Rejects message-specification uploads that do not identify themselves as ZIP archives.
   */
  @Test
  public void rejectsNonZipMessageSpecificationUpload() {
    MockMultipartFile input = new MockMultipartFile("file", "message-specification.xsd",
        "application/xml", "<xs:schema/>".getBytes());

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> service.validateMessageSpecification(input));
    assertEquals("A ZIP archive is required.", exception.getReason());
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
   * Classifies unexpected CMF failures as client input errors.
   */
  @Test
  public void rejectsUnexpectedCmfFailure() {
    NiemValidationService failingService = new NiemValidationService() {
      @Override
      public gov.niem.tools.api.validation.Test validateCmf(java.io.File file)
          throws IOException, SAXException, BadRequestException {
        throw new IOException("CMF resource unavailable");
      }
    };
    MockMultipartFile input = new MockMultipartFile("file", "model.cmf.xml",
        "application/xml", "<cmf/>".getBytes());

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> failingService.validateCmf(input));
    assertEquals("Unable to validate CMF XML: CMF resource unavailable", exception.getReason());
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

  /**
   * Keeps malformed schemas in the NDR report instead of aborting the archive validation.
   */
  @Test
  public void reportsMalformedSchemaDuringNdrValidation() throws Exception {
    Path schemaPath = Files.createTempFile("validation-malformed-", ".xsd");
    try {
      Files.writeString(schemaPath, "<xs:schema");

      List<gov.niem.tools.api.validation.Test> tests =
          new NdrValidationService().validateXsdWithNdr(List.of(schemaPath.toFile()), true);

      assertEquals(1, tests.size());
      assertEquals(TestResult.Status.error, tests.get(0).results.get(0).status);
      assertEquals("Unable to parse XML schema for NDR validation.", tests.get(0).comments);
      assertTrue(tests.get(0).results.get(0).message.contains("Unable to parse XML schema"));
    }
    finally {
      Files.deleteIfExists(schemaPath);
    }
  }
}
