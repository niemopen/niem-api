
package gov.niem.tools.api.validation.xml.catalog;

import gov.niem.tools.api.core.exceptions.BadRequestException;
import gov.niem.tools.api.validation.base.ValidationUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

/**
 * Verifies archive-local XML Catalog generation.
 */
public class XmlCatalogServiceTest {

  private final XmlCatalogService service = new XmlCatalogService();

  @TempDir
  Path tempDir;

  /**
   * Generates namespace mappings relative to the requested catalog directory.
   */
  @Test
  public void generatesCatalogAtRequestedPath() throws Exception {
    MockMultipartFile upload = this.zip(
        "xsd/one.xsd", "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
            + " targetNamespace=\"urn:one\"/>",
        "xsd/two.xsd", "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
            + " targetNamespace=\"urn:two\"/>");

    XmlCatalogService.GeneratedCatalog catalog = service.generate(upload, "catalog/");

    assertEquals("catalog/xml-catalog.xml", catalog.path());
    String document = new String(catalog.bytes(), java.nio.charset.StandardCharsets.UTF_8);
    assertTrue(document.contains("name=\"urn:one\""));
    assertTrue(document.contains("uri=\"../xsd/one.xsd\""));
  }

  /**
   * Derives the common schema directory when no catalog path is supplied.
   */
  @Test
  public void derivesCommonSchemaDirectory() throws Exception {
    MockMultipartFile upload = this.zip(
        "niem/one.xsd", "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
            + " targetNamespace=\"urn:one\"/>",
        "niem/two.xsd", "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
            + " targetNamespace=\"urn:two\"/>");

    assertEquals("niem/xml-catalog.xml", service.generate(upload, null).path());
  }

  /**
   * Reuses the archive catalog mapping implementation for extracted NDR schemas.
   */
  @Test
  public void generatesCatalogForExtractedFiles() throws Exception {
    Path schema = tempDir.resolve("schema.xsd");
    Files.writeString(schema, "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
        + " targetNamespace=\"urn:extracted\"/>");

    Path catalog = service.generateTemporary(List.of(schema.toFile())).toPath();
    try {
      String document = Files.readString(catalog);
      assertTrue(document.contains("name=\"urn:extracted\""));
      assertTrue(document.contains("uri=\"schema.xsd\""));
    }
    finally {
      Files.deleteIfExists(catalog);
    }
  }

  /**
   * Rejects catalog paths that could escape the uploaded archive.
   */
  @Test
  public void rejectsUnsafeCatalogPath() throws Exception {
    MockMultipartFile upload = this.zip("schema.xsd",
        "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
            + " targetNamespace=\"urn:test\"/>");

    assertThrows(BadRequestException.class, () -> service.generate(upload, "../catalog/"));
  }

  /**
   * Creates a small XSD ZIP upload.
   */
  private MockMultipartFile zip(String... entries) throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ZipOutputStream output = new ZipOutputStream(bytes)) {
      for (int index = 0; index < entries.length; index += 2) {
        output.putNextEntry(new ZipEntry(entries[index]));
        output.write(entries[index + 1].getBytes(java.nio.charset.StandardCharsets.UTF_8));
        output.closeEntry();
      }
    }
    return new MockMultipartFile("file", "schemas.zip", "application/zip", bytes.toByteArray());
  }
}
