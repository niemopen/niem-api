
package gov.niem.tools.api.validation.xml.catalog;

import gov.niem.tools.api.core.utils.FileUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Verifies managed temporary catalog files are removed after successful generation and failure.
 */
public class XmlCatalogCleanupTest {

  private final XmlCatalogService service = new XmlCatalogService();

  @TempDir
  Path tempDir;

  /**
   * Confirms generated temporary catalogs use the managed temporary-file lifecycle.
   */
  @Test
  public void generatedCatalogCanBeRemovedByManagedCleanup() throws Exception {
    Path schema = this.writeSchema(tempDir.resolve("schema.xsd"));
    Path catalog = service.generateTemporary(List.of(schema.toFile())).toPath();
    assertTrue(catalog.getFileName().toString().startsWith("niem-api-tmp-"));

    FileUtils.deleteTempFileQuietly(catalog);

    assertFalse(Files.exists(catalog));
  }

  /**
   * Confirms generated effective catalogs use the managed temporary-file lifecycle.
   */
  @Test
  public void effectiveCatalogCanBeRemovedByManagedCleanup() throws Exception {
    Path catalogDirectory = Files.createDirectory(tempDir.resolve("effective-catalog"));
    Path schemaDirectory = Files.createDirectory(tempDir.resolve("effective-xsd"));
    Path catalog = catalogDirectory.resolve(XmlCatalogService.CATALOG_FILENAME);
    Path schema = this.writeSchema(schemaDirectory.resolve("schema.xsd"));
    Files.writeString(catalog, "<catalog xmlns=\"urn:oasis:names:tc:entity:xmlns:xml:catalog\"/>");

    Path effectiveCatalog = service.generateEffective(catalog.toFile(), List.of(schema.toFile()))
        .toPath();
    try {
      assertTrue(effectiveCatalog.getFileName().toString()
          .startsWith("niem-api-tmp-validation-effective-"));
    }
    finally {
      FileUtils.deleteTempFileQuietly(effectiveCatalog);
    }

    assertFalse(Files.exists(effectiveCatalog));
  }

  /**
   * Confirms malformed supplied catalogs fail before retaining an effective temporary artifact.
   */
  @Test
  public void malformedCatalogDoesNotCreateEffectiveTemporaryFile() throws Exception {
    Path catalogDirectory = Files.createDirectory(tempDir.resolve("catalog"));
    Path schemaDirectory = Files.createDirectory(tempDir.resolve("xsd"));
    Path catalog = catalogDirectory.resolve(XmlCatalogService.CATALOG_FILENAME);
    Path schema = this.writeSchema(schemaDirectory.resolve("schema.xsd"));
    Files.writeString(catalog, "<catalog xmlns=\"urn:oasis:names:tc:entity:xmlns:xml:catalog\">");

    assertThrows(Exception.class,
        () -> service.generateEffective(catalog.toFile(), List.of(schema.toFile())));

    try (var paths = Files.list(catalogDirectory)) {
      assertFalse(paths.anyMatch(path -> path.getFileName().toString()
          .startsWith("niem-api-tmp-validation-effective-")));
    }
  }

  /**
   * Writes a minimal schema with a target namespace.
   */
  private Path writeSchema(Path schema) throws Exception {
    Files.writeString(schema, "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
        + " targetNamespace=\"urn:cleanup\"/>");
    return schema;
  }
}
