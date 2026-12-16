
package gov.niem.tools.api.validation.niem;

import gov.niem.tools.api.validation.TestResult;
import gov.niem.tools.api.validation.niem.ndr.NdrValidationService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

/**
 * Verifies deterministic message-catalog discovery.
 */
public class NiemValidationServiceTest {

  @TempDir
  Path tempDir;

  @Test
  public void selectsTheOnlyRecognizedCatalog() throws Exception {
    File catalog = createFile("iepd-catalog.xml");

    NiemValidationService.MessageCatalogSelection selection =
        NiemValidationService.selectMessageCatalog(List.of(catalog));

    assertEquals(catalog, selection.file());
    assertNull(selection.error());
  }

  @Test
  public void reportsDuplicateCatalogs() throws Exception {
    File first = Files.createDirectories(tempDir.resolve("first"))
        .resolve("mpd-catalog.xml").toFile();
    File second = Files.createDirectories(tempDir.resolve("second"))
        .resolve("mpd-catalog.xml").toFile();
    Files.createFile(first.toPath());
    Files.createFile(second.toPath());

    NiemValidationService.MessageCatalogSelection selection =
        NiemValidationService.selectMessageCatalog(List.of(second, first));

    assertNull(selection.file());
    assertEquals("Multiple mpd-catalog.xml files were found", selection.error());
  }

  @Test
  public void reportsMixedCatalogVersions() throws Exception {
    File mpdCatalog = createFile("mpd-catalog.xml");
    File iepdCatalog = createFile("iepd-catalog.xml");

    NiemValidationService.MessageCatalogSelection selection =
        NiemValidationService.selectMessageCatalog(List.of(iepdCatalog, mpdCatalog));

    assertNull(selection.file());
    assertEquals("Both mpd-catalog.xml and iepd-catalog.xml were found", selection.error());
  }

  @Test
  public void reportsMissingCatalogWithoutSelectingAnUnrecognizedName() throws Exception {
    File unrecognized = createFile("catalog.xml");

    NiemValidationService.MessageCatalogSelection selection =
        NiemValidationService.selectMessageCatalog(List.of(unrecognized));

    assertNull(selection.file());
    assertEquals("No recognized message catalog was found", selection.error());
  }

  /**
   * Keeps malformed embedded catalog input as a validation result instead of aborting the
   * containing message specification.
   */
  @Test
  public void reportsMalformedEmbeddedCatalog() throws Exception {
    Path catalogPath = tempDir.resolve("xml-catalog.xml");
    Files.writeString(catalogPath, "<catalog");

    NiemValidationService service = new NiemValidationService();
    gov.niem.tools.api.validation.xml.XmlValidationService xmlService =
        new gov.niem.tools.api.validation.xml.XmlValidationService() {
          @Override
          public gov.niem.tools.api.validation.Test validateXmlCatalog(File file)
              throws Exception {
            throw new org.xml.sax.SAXException("malformed catalog");
          }
        };
    service.xmlValidationService = xmlService;

    List<gov.niem.tools.api.validation.Test> tests = new java.util.LinkedList<>();
    service.testXmlCatalogsValidation(tests, List.of(catalogPath.toFile()));

    assertEquals(1, tests.size());
    assertEquals(TestResult.Status.error, tests.get(0).status);
    assertEquals(gov.niem.tools.api.validation.Test.Severity.error,
        tests.get(0).severity);
    assertEquals("Unable to parse XML catalog.", tests.get(0).comments);
    assertEquals("xml-catalog.xml", tests.get(0).results.get(0).location);
    assertTrue(tests.get(0).results.get(0).message.contains("Unable to parse XML catalog"));
  }

  /**
   * Keeps non-SAX embedded catalog failures inside the composite validation report.
   */
  @Test
  public void reportsUnexpectedEmbeddedCatalogFailure() throws Exception {
    Path catalogPath = tempDir.resolve("xml-catalog.xml");
    Files.writeString(catalogPath, "<catalog/>");

    NiemValidationService service = new NiemValidationService();
    gov.niem.tools.api.validation.xml.XmlValidationService xmlService =
        new gov.niem.tools.api.validation.xml.XmlValidationService() {
          @Override
          public gov.niem.tools.api.validation.Test validateXmlCatalog(File file)
              throws Exception {
            throw new java.io.IOException("catalog resource unavailable");
          }
        };
    service.xmlValidationService = xmlService;

    List<gov.niem.tools.api.validation.Test> tests = new java.util.LinkedList<>();
    service.testXmlCatalogsValidation(tests, List.of(catalogPath.toFile()));

    assertEquals(1, tests.size());
    assertEquals(TestResult.Status.error, tests.get(0).status);
    assertEquals("Unable to validate XML catalog.", tests.get(0).comments);
    assertEquals("catalog resource unavailable", tests.get(0).results.get(0).comment);
    assertEquals("xml-catalog.xml", tests.get(0).results.get(0).location);
  }

  /**
   * Preserves earlier composite results when the NDR service fails at archive scope.
   */
  @Test
  public void reportsUnexpectedNdrServiceFailure() throws Exception {
    ByteArrayOutputStream archiveBytes = new ByteArrayOutputStream();
    try (ZipOutputStream archive = new ZipOutputStream(archiveBytes)) {
      archive.putNextEntry(new ZipEntry("schema.xsd"));
      archive.write(("<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
          + " targetNamespace=\"urn:test\"/>").getBytes());
      archive.closeEntry();
    }

    NiemValidationService service = new NiemValidationService();
    service.xmlValidationService = new gov.niem.tools.api.validation.xml.XmlValidationService() {
      @Override
      public gov.niem.tools.api.validation.Test validateXsd(File[] files,
          java.nio.file.Path allowedDirectory) {
        return new gov.niem.tools.api.validation.Test("xsd-validation");
      }
    };
    service.ndrValidationService = new NdrValidationService() {
      @Override
      public List<gov.niem.tools.api.validation.Test> validateXsdWithNdr(List<File> files,
          Boolean skipNiem) throws Exception {
        throw new java.io.IOException("NDR service unavailable");
      }
    };

    MockMultipartFile input = new MockMultipartFile("file", "message-specification.zip",
        "application/zip", archiveBytes.toByteArray());
    List<gov.niem.tools.api.validation.Test> tests =
        service.validateMessageSpecification(input);

    assertEquals(3, tests.size());
    gov.niem.tools.api.validation.Test ndrFailure = tests.get(2);
    assertEquals("ndr-validation", ndrFailure.id);
    assertEquals(TestResult.Status.error, ndrFailure.status);
    assertEquals("Unable to run NDR validation.", ndrFailure.comments);
    assertEquals("NDR service unavailable", ndrFailure.results.get(0).comment);
    assertEquals("", ndrFailure.results.get(0).location);
  }

  /**
   * Preserves composite validation when the XSD validator fails unexpectedly.
   */
  @Test
  public void reportsUnexpectedXsdValidationFailure() throws Exception {
    ByteArrayOutputStream archiveBytes = new ByteArrayOutputStream();
    try (ZipOutputStream archive = new ZipOutputStream(archiveBytes)) {
      archive.putNextEntry(new ZipEntry("schema.xsd"));
      archive.write(("<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
          + " targetNamespace=\"urn:test\"/>").getBytes());
      archive.closeEntry();
    }

    NiemValidationService service = new NiemValidationService();
    service.xmlValidationService = new gov.niem.tools.api.validation.xml.XmlValidationService() {
      @Override
      public gov.niem.tools.api.validation.Test validateXsd(File[] files,
          java.nio.file.Path allowedDirectory) {
        throw new IllegalStateException("XSD validator unavailable");
      }
    };

    MockMultipartFile input = new MockMultipartFile("file", "message-specification.zip",
        "application/zip", archiveBytes.toByteArray());
    List<gov.niem.tools.api.validation.Test> tests =
        service.validateMessageSpecification(input);

    assertEquals(3, tests.size());
    gov.niem.tools.api.validation.Test xsdFailure = tests.get(1);
    assertEquals("xsd-validation", xsdFailure.id);
    assertEquals(TestResult.Status.error, xsdFailure.status);
    assertEquals("Unable to validate XML schemas.", xsdFailure.comments);
    assertEquals("XSD validator unavailable", xsdFailure.results.get(0).comment);
  }

  /**
   * Supplies the extracted archive root when validating message-specification schema relationships.
   */
  @Test
  public void validatesMessageSpecificationSchemasWithinArchiveBoundary() throws Exception {
    ByteArrayOutputStream archiveBytes = new ByteArrayOutputStream();
    try (ZipOutputStream archive = new ZipOutputStream(archiveBytes)) {
      archive.putNextEntry(new ZipEntry("iepd-catalog.xml"));
      archive.write("<catalog/>".getBytes());
      archive.closeEntry();
      archive.putNextEntry(new ZipEntry("common.xsd"));
      archive.write("<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\"/>".getBytes());
      archive.closeEntry();
      archive.putNextEntry(new ZipEntry("main.xsd"));
      archive.write(("<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\">"
          + "<xs:include schemaLocation=\"common.xsd\"/>"
          + "</xs:schema>").getBytes());
      archive.closeEntry();
    }

    final Path[] allowedDirectory = new Path[1];
    NiemValidationService service = new NiemValidationService();
    service.xmlValidationService = new gov.niem.tools.api.validation.xml.XmlValidationService() {
      @Override
      public gov.niem.tools.api.validation.Test validateXsd(File[] files, Path allowedPath)
          throws org.xml.sax.SAXException, java.io.IOException {
        allowedDirectory[0] = allowedPath;
        return super.validateXsd(files, allowedPath);
      }
    };
    service.ndrValidationService = new NdrValidationService() {
      @Override
      public List<gov.niem.tools.api.validation.Test> validateXsdWithNdr(List<File> files,
          Boolean skipNiem) {
        return List.of();
      }
    };

    MockMultipartFile input = new MockMultipartFile("file", "message-specification.zip",
        "application/zip", archiveBytes.toByteArray());
    List<gov.niem.tools.api.validation.Test> tests =
        service.validateMessageSpecification(input);

    assertTrue(allowedDirectory[0] != null);
    assertEquals(2, tests.size());
    assertEquals("validate-xsd", tests.get(1).id);
    assertEquals(TestResult.Status.passed, tests.get(1).status);
  }

  /**
   * Includes consistent severity and summary metadata for an unrecognized catalog filename.
   */
  @Test
  public void reportsUnrecognizedCatalogWithFailureMetadata() throws Exception {
    File catalog = createFile("catalog.xml");
    Files.writeString(catalog.toPath(), "<catalog/>");

    NiemValidationService service = new NiemValidationService();
    gov.niem.tools.api.validation.Test result = service.validateMessageCatalog(catalog);

    assertEquals(TestResult.Status.error, result.status);
    assertEquals(gov.niem.tools.api.validation.Test.Severity.error, result.severity);
    assertEquals("No message catalog with a recognized name found", result.comments);
    assertEquals("catalog.xml", result.results.get(0).location);
    assertEquals("Recognized message catalog names are mpd-catalog.xml (for version 3.0 of the "
        + "IEPD specification) or iepd-catalog.xml (for version 5.0 of the IEPD specification)",
        result.results.get(0).comment);
  }

  /**
   * Creates a catalog fixture file with the requested basename.
   */
  private File createFile(String filename) throws Exception {
    return Files.createFile(tempDir.resolve(filename)).toFile();
  }
}
