
package gov.niem.tools.api.validation.niem;

import gov.niem.tools.api.validation.TestResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
    assertNull(selection.error());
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
    assertTrue(tests.get(0).results.get(0).message.contains("Unable to parse XML catalog"));
  }

  /**
   * Creates a catalog fixture file with the requested basename.
   */
  private File createFile(String filename) throws Exception {
    return Files.createFile(tempDir.resolve(filename)).toFile();
  }
}
