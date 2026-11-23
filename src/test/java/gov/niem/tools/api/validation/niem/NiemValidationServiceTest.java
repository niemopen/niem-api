
package gov.niem.tools.api.validation.niem;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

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
   * Creates a catalog fixture file with the requested basename.
   */
  private File createFile(String filename) throws Exception {
    return Files.createFile(tempDir.resolve(filename)).toFile();
  }
}
