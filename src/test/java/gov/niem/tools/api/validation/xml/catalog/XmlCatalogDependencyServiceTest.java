
package gov.niem.tools.api.validation.xml.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Verifies required XML Catalog dependency resolution for NDR evaluation.
 */
public class XmlCatalogDependencyServiceTest {

  private final XmlCatalogDependencyService service = new XmlCatalogDependencyService();

  @TempDir
  Path tempDir;

  /**
   * Reports an imported namespace with no catalog mapping as unresolved.
   */
  @Test
  public void reportsMissingImportedNamespaceMapping() throws Exception {
    Path schema = this.writeSchema("urn:missing");
    Path catalog = this.writeCatalog(
        "<catalog xmlns=\"urn:oasis:names:tc:entity:xmlns:xml:catalog\"/>");

    XmlCatalogDependencyService.CatalogDependency dependency =
        service.findUnavailableDependency(schema.toFile(), catalog.toFile(), tempDir);

    assertEquals("xml_catalog_unresolved_namespace", dependency.reasonCode());
  }

  /**
   * Resolves required mappings from a reachable local nextCatalog.
   */
  @Test
  public void resolvesReachableNextCatalogMapping() throws Exception {
    Path importedSchema = tempDir.resolve("dependency.xsd");
    Files.writeString(importedSchema, "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
        + " targetNamespace=\"urn:required\"/>");
    Path schema = this.writeSchema("urn:required");
    Files.writeString(tempDir.resolve("linked.xml"),
        "<catalog xmlns=\"urn:oasis:names:tc:entity:xmlns:xml:catalog\">"
            + "<uri name=\"urn:required\" uri=\"dependency.xsd\"/></catalog>");
    Path catalog = this.writeCatalog(
        "<catalog xmlns=\"urn:oasis:names:tc:entity:xmlns:xml:catalog\">"
            + "<nextCatalog catalog=\"linked.xml\"/></catalog>");

    assertNull(service.findUnavailableDependency(schema.toFile(), catalog.toFile(), tempDir));
  }

  /**
   * Blocks a mapping that escapes the extracted archive root.
   */
  @Test
  public void blocksMappingOutsideAllowedRoot() throws Exception {
    Path outside = Files.createTempFile("catalog-dependency-outside", ".xsd");
    try {
      Path schema = this.writeSchema("urn:external");
      Path catalog = this.writeCatalog(
          "<catalog xmlns=\"urn:oasis:names:tc:entity:xmlns:xml:catalog\">"
              + "<uri name=\"urn:external\" uri=\""
              + outside.toString().replace('\\', '/') + "\"/></catalog>");

      XmlCatalogDependencyService.CatalogDependency dependency =
          service.findUnavailableDependency(schema.toFile(), catalog.toFile(), tempDir);

      assertEquals("xml_catalog_external_target", dependency.reasonCode());
    }
    finally {
      Files.deleteIfExists(outside);
    }
  }

  /**
   * Writes a schema importing the supplied namespace.
   */
  private Path writeSchema(String namespace) throws Exception {
    Path schema = tempDir.resolve("schema-" + namespace.replace(':', '-') + ".xsd");
    Files.writeString(schema, "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\">"
        + "<xs:import namespace=\"" + namespace + "\"/></xs:schema>");
    return schema;
  }

  /**
   * Writes a catalog beneath the temporary archive root.
   */
  private Path writeCatalog(String contents) throws Exception {
    Path catalog = tempDir.resolve("xml-catalog.xml");
    Files.writeString(catalog, contents);
    return catalog;
  }
}
