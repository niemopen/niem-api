package gov.niem.tools.api.validation.xml;

import gov.niem.tools.api.TestUtils;
import gov.niem.tools.api.core.exceptions.BadRequestException;
import gov.niem.tools.api.validation.TestResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import lombok.extern.log4j.Log4j2;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.w3c.dom.ls.LSException;
import org.xml.sax.SAXException;

/**
 * Test XML validation.
 */
@Log4j2
public class XmlValidationServiceTest {

  private final XmlValidationService xmlValidationService = new XmlValidationService();

  /**
   * Handles absent XML test arrays and incomplete result rows while renaming a test.
   */
  @Test
  public void renamesXmlTestWithoutNullPointerFailures() throws Exception {
    Method getXmlTest = XmlValidationService.class.getDeclaredMethod("getXmlTest",
        gov.niem.tools.api.validation.Test[].class, String.class, String.class);
    getXmlTest.setAccessible(true);

    assertNull(getXmlTest.invoke(xmlValidationService, new Object[] {null, "id", "description"}));

    gov.niem.tools.api.validation.Test test =
        new gov.niem.tools.api.validation.Test("old-id");
    test.results.add(null);
    test.results.add(new TestResult("old-id"));
    Object renamed = getXmlTest.invoke(xmlValidationService, new Object[] {
      new gov.niem.tools.api.validation.Test[] {
        new gov.niem.tools.api.validation.Test("xsd"), test
      }, "new-id", "description"
    });

    assertEquals(test, renamed);
    assertEquals("new-id", test.id);
    assertEquals("new-id", test.results.get(1).testId);
  }

  /**
   * Test XML schema validation of a single, small, valid XSD file
   * returns a passed test result.
   */
  @Test
  public void checkXsdValidation_Single_Valid() throws IOException, SAXException {
    File xsdFile = TestUtils.getResourcesFile("validation/xml/single/person.xsd");
    File[] xsdFiles = {xsdFile};

    gov.niem.tools.api.validation.Test test = xmlValidationService.validateXsd(xsdFiles);

    log.debug("{}", test);

    assertEquals(1, test.countPassed(), "The valid XSD file should have a passing test result");
    assertEquals(0, test.countErrors(), "The valid XSD file should have 0 errors.");
  }

  /**
   * Test XML schema validation of a single, small, invalid XSD file
   * returns errors.
   */
  @Test
  public void checkXsdValidation_Single_Invalid() throws IOException, SAXException {
    File xsdFile = TestUtils.getResourcesFile("validation/xml/single/person-invalid.xsd");
    File[] xsdFiles = {xsdFile};

    gov.niem.tools.api.validation.Test test = xmlValidationService.validateXsd(xsdFiles);
    xmlValidationService.logTestResults(test);

    log.debug("{}", test);

    // Check passed and error results
    assertEquals(0, test.countPassed(), "The invalid XSD file should not have passing results");
    assertEquals(3, test.countErrors(), "The invalid XSD file should have 3 errors.");

    // Check error result has entity category and component name
    TestResult result = test.results.get(0);
    assertEquals("xs:element", result.entityCategory);
    assertEquals("city", result.entity);
  }

  /**
   * Test XML schema validation of multiple valid XSD files returns a passed test result.
   */
  @Test
  public void checkXsdValidation_Multi_Valid() throws Exception {
    File zipFile = TestUtils.getResourcesFile("validation/xml/multi/CrashDriver-valid.zip");

    System.out.println("absolute path: " + zipFile.getAbsolutePath());
    System.out.println("exists: " + zipFile.exists());

    gov.niem.tools.api.validation.Test test = xmlValidationService.validateXsdZip(zipFile);
    xmlValidationService.logTestResults(test);

    assertEquals(1, test.countPassed());
    assertEquals(0, test.countErrors());
  }

  /**
   * Test XML schema validation of multiple invalid XSD files returns errors.
   * Note: Filename spaces in resources folder are not handled correctly.
   */
  @Test
  public void checkXsdValidation_Multi_Invalid() throws Exception {
    File zipFile = TestUtils.getResourcesFile("validation/xml/multi/CrashDriver-invalid.zip");

    gov.niem.tools.api.validation.Test test = xmlValidationService.validateXsdZip(zipFile);
    xmlValidationService.logTestResults(test);

    assertEquals(0, test.countPassed());
    assertEquals(1, test.countErrors());

    // Check error result has entity category and component name
    TestResult result = test.results.get(0);
    assertEquals("xs:element", result.entityCategory);
    assertEquals("LicenseAugmentation", result.entity);
  }

  /**
   * Applies archive-local schema resolution through the public ZIP validation operation.
   */
  @Test
  public void checkXsdValidationZip_AllowsContainedImport() throws Exception {
    Path zipPath = Files.createTempFile("contained-schema-", ".zip");
    try {
      try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(zipPath))) {
        output.putNextEntry(new ZipEntry("common.xsd"));
        output.write(("<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\" "
            + "targetNamespace=\"urn:common\"/>").getBytes());
        output.closeEntry();
        output.putNextEntry(new ZipEntry("main.xsd"));
        output.write(("<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\">"
            + "<xs:import namespace=\"urn:common\" schemaLocation=\"common.xsd\"/>"
            + "</xs:schema>").getBytes());
        output.closeEntry();
      }

      gov.niem.tools.api.validation.Test test = xmlValidationService.validateXsdZip(
          zipPath.toFile());

      assertEquals(1, test.countPassed());
      assertEquals(0, test.countErrors());
    }
    finally {
      Files.deleteIfExists(zipPath);
    }
  }

  /**
   * Applies archive-root containment through the public ZIP validation operation.
   */
  @Test
  public void checkXsdValidationZipRejectsEscapingImport() throws Exception {
    Path zipPath = Files.createTempFile("escaping-schema-", ".zip");
    try {
      try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(zipPath))) {
        output.putNextEntry(new ZipEntry("main.xsd"));
        output.write(("<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\">"
            + "<xs:import schemaLocation=\"../outside.xsd\"/>"
            + "</xs:schema>").getBytes());
        output.closeEntry();
      }

      gov.niem.tools.api.validation.Test test = xmlValidationService.validateXsdZip(
          zipPath.toFile());

      assertEquals(0, test.countPassed());
      assertTrue(test.countErrors() > 0);
    }
    finally {
      Files.deleteIfExists(zipPath);
    }
  }

  /**
   * Rejects an archive schema relationship that escapes the extracted archive root.
   */
  @Test
  public void checkMessageSpecificationSchemaRejectsEscapingImport() throws Exception {
    Path archivePath = Files.createTempDirectory("message-schema-archive-");
    Path outsideSchema = Files.createTempFile(archivePath.getParent(), "outside-schema-", ".xsd");
    try {
      Files.writeString(outsideSchema,
          "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\"/>");
      Path schemaPath = archivePath.resolve("main.xsd");
      Files.writeString(schemaPath,
          "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\">"
              + "<xs:include schemaLocation=\"../" + outsideSchema.getFileName() + "\"/>"
              + "</xs:schema>");

      Exception exception = assertThrows(Exception.class,
          () -> xmlValidationService.validateXsd(new File[] {schemaPath.toFile()}, archivePath));

      assertTrue(exception.getMessage().contains("schema")
          || exception.getMessage().contains("resource"));
    }
    finally {
      Files.deleteIfExists(outsideSchema);
      Files.walk(archivePath).sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
        try {
          Files.deleteIfExists(path);
        }
        catch (IOException ignored) {
          // Preserve the original validation result.
        }
      });
    }
  }

  /**
   * Accepts an archive schema relationship that remains below the extracted archive root.
   */
  @Test
  public void checkMessageSpecificationSchemaAllowsContainedInclude() throws Exception {
    Path archivePath = Files.createTempDirectory("message-schema-archive-");
    try {
      Files.writeString(archivePath.resolve("common.xsd"),
          "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\"/> ");
      Path schemaPath = archivePath.resolve("main.xsd");
      Files.writeString(schemaPath,
          "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\">"
              + "<xs:include schemaLocation=\"common.xsd\"/>"
              + "</xs:schema>");

      gov.niem.tools.api.validation.Test test = xmlValidationService.validateXsd(
          new File[] {schemaPath.toFile()}, archivePath);

      assertEquals(1, test.countPassed());
      assertEquals(0, test.countErrors());
    }
    finally {
      Files.walk(archivePath).sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
        try {
          Files.deleteIfExists(path);
        }
        catch (IOException ignored) {
          // Preserve the original validation result.
        }
      });
    }
  }

  /**
   * Check for two passing tests for a valid XML instance and a valid XML schema.
   */
  @Test
  public void checkXmlValidation_Single_Valid() throws IOException, SAXException {
    File xmlFile = TestUtils.getResourcesFile("validation/xml/single/person.xml");
    File xsdFile = TestUtils.getResourcesFile("validation/xml/single/person.xsd");

    this.testXmlValidation(xmlFile, xsdFile, 0, 0);
  }

  /**
   * Check for a passing XML schema validation test and an XML instance validation
   * test with errors.
   */
  @Test
  public void checkXmlValidation_Single_Invalid() throws IOException, SAXException {
    File xmlFile = TestUtils.getResourcesFile("validation/xml/single/person-invalid.xml");
    File xsdFile = TestUtils.getResourcesFile("validation/xml/single/person.xsd");

    gov.niem.tools.api.validation.Test[] tests = this.testXmlValidation(xmlFile, xsdFile, 0, 3);

    List<TestResult> results = tests[1].results;

    // Check tag names on error results
    assertEquals("zip", results.get(0).entity);
    assertEquals("zip", results.get(1).entity);
    assertEquals("extra", results.get(2).entity);
  }

  @Test
  public void checkXmlValidation_Single_Valid_InvalidSchema() throws SAXException, IOException {
    File xmlFile = TestUtils.getResourcesFile("validation/xml/single/person.xml");
    File xsdFile = TestUtils.getResourcesFile("validation/xml/single/person-invalid.xsd");

    gov.niem.tools.api.validation.Test[] tests =
        this.testXmlValidation(xmlFile, xsdFile, 3, 1);
    assertEquals(gov.niem.tools.api.validation.Test.Severity.error, tests[1].severity);
    TestResult skippedResult = tests[1].results.get(0);
    assertEquals("", skippedResult.comment);
    assertEquals(XmlValidationUtils.getRelativePath(xmlFile.getCanonicalPath()),
        skippedResult.location);

  }

  /**
   * Rejects a document type declaration before external entities can be resolved.
   */
  @Test
  public void rejectsExternalEntityDeclarations() throws Exception {
    Path xmlPath = Files.createTempFile("validation-xxe-", ".xml");
    Path secretPath = Files.createTempFile("validation-secret-", ".txt");
    try {
      Files.writeString(secretPath, "secret");
      Files.writeString(xmlPath, "<!DOCTYPE root [<!ENTITY secret SYSTEM '"
          + secretPath.toUri() + "'>]><root>&secret;</root>");

      assertThrows(org.xml.sax.SAXParseException.class,
          () -> gov.niem.tools.api.validation.base.ValidationUtils.getDocument(xmlPath.toFile()));
    }
    finally {
      Files.deleteIfExists(xmlPath);
      Files.deleteIfExists(secretPath);
    }
  }

  /**
   * Rejects uploaded files whose filename does not identify a supported validation format.
   */
  @Test
  public void rejectsUnsupportedXsdUploadFormat() {
    MockMultipartFile input = new MockMultipartFile("file", "schema.txt", "text/plain",
        "not a schema".getBytes());

    assertThrows(BadRequestException.class, () -> xmlValidationService.validateXsd(input));
  }

  /**
   * Reports malformed XSD syntax as a client input error.
   */
  @Test
  public void rejectsMalformedXsdUpload() {
    MockMultipartFile input = new MockMultipartFile("file", "schema.xsd", "application/xml",
        "<xs:schema".getBytes());

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> xmlValidationService.validateXsd(input));
    org.junit.jupiter.api.Assertions.assertTrue(exception.getReason().contains("XML schema"));
  }

  /**
   * Classifies unexpected XSD validation failures as client input errors.
   */
  @Test
  public void rejectsUnexpectedXsdValidationFailure() {
    XmlValidationService failingService = new XmlValidationService() {
      @Override
      public gov.niem.tools.api.validation.Test validateXsd(File[] files) throws IOException {
        throw new IOException("schema resource unavailable");
      }
    };
    MockMultipartFile input = new MockMultipartFile("file", "schema.xsd", "application/xml",
        "<xs:schema/>".getBytes());

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> failingService.validateXsd(input));
    assertEquals("Unable to validate XML schema: schema resource unavailable",
        exception.getReason());
  }

  /**
   * Reports malformed XML instance syntax as a client input error.
   */
  @Test
  public void rejectsMalformedXmlUpload() {
    MockMultipartFile xml = new MockMultipartFile("xml", "person.xml", "application/xml",
        "<person>".getBytes());
    MockMultipartFile xsd = new MockMultipartFile("xsd", "person.xsd", "application/xml",
        ("<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\">"
            + "<xs:element name=\"person\"/>"
            + "</xs:schema>").getBytes());

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> xmlValidationService.validateXml(xml, xsd));
    org.junit.jupiter.api.Assertions.assertTrue(
        exception.getReason().contains("XML or XML schema input"));
  }

  /**
   * Classifies unexpected XML-instance validation failures as client input errors.
   */
  @Test
  public void rejectsUnexpectedXmlValidationFailure() {
    XmlValidationService failingService = new XmlValidationService() {
      @Override
      public gov.niem.tools.api.validation.Test[] validateXml(File xmlFile, File[] xsdFiles)
          throws IOException {
        throw new IOException("instance resource unavailable");
      }
    };
    MockMultipartFile xml = new MockMultipartFile("xml", "person.xml", "application/xml",
        "<person/>".getBytes());
    MockMultipartFile xsd = new MockMultipartFile("xsd", "person.xsd", "application/xml",
        "<xs:schema/>".getBytes());

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> failingService.validateXml(xml, xsd));
    assertEquals("Unable to validate XML or XML schema input: instance resource unavailable",
        exception.getReason());
  }

  /**
   * Rejects empty XSD uploads before temporary files or parsers are used.
   */
  @Test
  public void rejectsEmptyXsdUpload() {
    MockMultipartFile input = new MockMultipartFile("file", "schema.xsd", "application/xml",
        new byte[0]);

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> xmlValidationService.validateXsd(input));
    assertEquals("Uploaded file must not be empty.", exception.getReason());
  }

  /**
   * Classifies unexpected XML-catalog failures as client input errors.
   */
  @Test
  public void rejectsUnexpectedXmlCatalogFailure() {
    XmlValidationService failingService = new XmlValidationService() {
      @Override
      public gov.niem.tools.api.validation.Test validateXmlCatalog(File file) throws Exception {
        throw new IOException("catalog resource unavailable");
      }
    };
    MockMultipartFile input = new MockMultipartFile("file", "catalog.xml", "application/xml",
        "<catalog/>".getBytes());

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> failingService.validateXmlCatalog(input));
    assertEquals("Unable to validate XML catalog: catalog resource unavailable",
        exception.getReason());
  }

  /**
   * Reports malformed ZIP uploads as client input errors instead of parser exceptions.
   */
  @Test
  public void rejectsMalformedXsdZipUpload() {
    MockMultipartFile input = new MockMultipartFile("file", "schemas.zip", "application/zip",
        "not a ZIP archive".getBytes());

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> xmlValidationService.validateXsd(input));
    org.junit.jupiter.api.Assertions.assertTrue(exception.getReason().contains("ZIP archive"));
  }

  /**
   * Verifies that the bundled valid XML catalog remains structurally valid.
   */
  @Test
  public void acceptsValidXmlCatalog() throws Exception {
    File catalog = TestUtils.getResourcesFile(
        "validation/xml/catalog/xml-catalog-valid.xml");

    gov.niem.tools.api.validation.Test test = xmlValidationService.validateXmlCatalog(catalog);

    assertEquals(0, test.countErrors());
  }

  /**
   * Reports archive-dependent checks as unavailable for a standalone catalog request.
   */
  @Test
  public void reportsUnavailableArchiveChecks() {
    List<gov.niem.tools.api.validation.Test> tests =
        xmlValidationService.createUnavailableXmlCatalogChecks();

    assertEquals(4, tests.size());
    assertTrue(tests.stream().allMatch(test ->
         test.evaluationState
             == gov.niem.tools.api.validation.Test.EvaluationState.insufficient_info
             && "xml_catalog_unavailable".equals(test.reasonCode)
             && !test.ran
             && test.status == TestResult.Status.unset), tests.toString());
  }

  /**
   * Validates catalog targets and coverage within an extracted archive.
   */
  @Test
  public void validatesExtractedXmlCatalogArchive() throws Exception {
    Path archivePath = Files.createTempDirectory("catalog-archive-");
    try {
      Path schemaPath = archivePath.resolve("xsd/person.xsd");
      Files.createDirectories(schemaPath.getParent());
      Files.writeString(schemaPath, "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
          + " targetNamespace=\"urn:person\"/>");
      Path catalogPath = archivePath.resolve("catalog/xml-catalog.xml");
      Files.createDirectories(catalogPath.getParent());
      Files.writeString(catalogPath, catalog("urn:person", "../xsd/person.xsd"));

      List<gov.niem.tools.api.validation.Test> tests =
          xmlValidationService.validateXmlCatalogArchive(catalogPath.toFile(), archivePath);

      assertEquals(5, tests.size());
      assertTrue(tests.stream().allMatch(test -> test.countErrors() == 0), tests.toString());
      assertTrue(tests.stream().anyMatch(test -> "xml_catalog_schema_coverage".equals(test.id)));
    }
    finally {
      deleteTree(archivePath);
    }
  }

  /**
   * Reports catalog targets that escape the extracted archive.
   */
  @Test
  public void rejectsExtractedXmlCatalogArchiveEscape() throws Exception {
    Path archivePath = Files.createTempDirectory("catalog-archive-");
    try {
      Path catalogPath = archivePath.resolve("xml-catalog.xml");
      Files.writeString(catalogPath, catalog("urn:person", "../outside.xsd"));

      List<gov.niem.tools.api.validation.Test> tests =
          xmlValidationService.validateXmlCatalogArchive(catalogPath.toFile(), archivePath);

      gov.niem.tools.api.validation.Test targetTest = tests.stream()
          .filter(test -> "xml_catalog_target_resolution".equals(test.id))
          .findFirst().orElseThrow();
      assertEquals(1, targetTest.countErrors());
      assertEquals("xml_catalog_archive_escape", targetTest.results.get(0).reasonCode);
    }
    finally {
      deleteTree(archivePath);
    }
  }

  /**
   * Reports catalog mappings whose schema target namespace does not match the catalog name.
   */
  @Test
  public void rejectsXmlCatalogNamespaceMismatch() throws Exception {
    Path archivePath = Files.createTempDirectory("catalog-archive-");
    try {
      Path schemaPath = archivePath.resolve("person.xsd");
      Files.writeString(schemaPath, "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
          + " targetNamespace=\"urn:actual\"/>");
      Path catalogPath = archivePath.resolve("xml-catalog.xml");
      Files.writeString(catalogPath, catalog("urn:declared", "person.xsd"));

      List<gov.niem.tools.api.validation.Test> tests =
          xmlValidationService.validateXmlCatalogArchive(catalogPath.toFile(), archivePath);

      gov.niem.tools.api.validation.Test namespaceTest = tests.stream()
          .filter(test -> "xml_catalog_schema_namespace_matching".equals(test.id))
          .findFirst().orElseThrow();
      assertEquals(1, namespaceTest.countErrors());
      assertEquals("xml_catalog_namespace_mismatch", namespaceTest.results.get(0).reasonCode);
    }
    finally {
      deleteTree(archivePath);
    }
  }

  /**
   * Reports a missing linked catalog in an extracted archive.
   */
  @Test
  public void reportsMissingNextCatalog() throws Exception {
    Path archivePath = Files.createTempDirectory("catalog-archive-");
    try {
      Path catalogPath = archivePath.resolve("xml-catalog.xml");
      Files.writeString(catalogPath, nextCatalog("missing.xml"));

      List<gov.niem.tools.api.validation.Test> tests =
          xmlValidationService.validateXmlCatalogArchive(catalogPath.toFile(), archivePath);

      gov.niem.tools.api.validation.Test nextCatalogTest = tests.stream()
          .filter(test -> "xml_catalog_next_catalog_resolution".equals(test.id))
          .findFirst().orElseThrow();
      assertEquals("xml_catalog_missing_catalog", nextCatalogTest.results.get(0).reasonCode);
      assertEquals(TestResult.Status.error, nextCatalogTest.results.get(0).status);
    }
    finally {
      deleteTree(archivePath);
    }
  }

  /**
   * Detects cycles in archive-local nextCatalog links.
   */
  @Test
  public void detectsNextCatalogCycle() throws Exception {
    Path archivePath = Files.createTempDirectory("catalog-archive-");
    try {
      Files.writeString(archivePath.resolve("xml-catalog.xml"), nextCatalog("linked.xml"));
      Files.writeString(archivePath.resolve("linked.xml"), nextCatalog("xml-catalog.xml"));

      List<gov.niem.tools.api.validation.Test> tests =
          xmlValidationService.validateXmlCatalogArchive(
              archivePath.resolve("xml-catalog.xml").toFile(), archivePath);

      gov.niem.tools.api.validation.Test nextCatalogTest = tests.stream()
          .filter(test -> "xml_catalog_next_catalog_resolution".equals(test.id))
          .findFirst().orElseThrow();
      assertTrue(nextCatalogTest.results.stream()
          .anyMatch(result -> "xml_catalog_cycle".equals(result.reasonCode)));
    }
    finally {
      deleteTree(archivePath);
    }
  }

  /**
   * Rejects external catalog targets even when the catalog itself is inside the archive.
   */
  @Test
  public void rejectsExternalXmlCatalogTarget() throws Exception {
    Path archivePath = Files.createTempDirectory("catalog-archive-");
    try {
      Path catalogPath = archivePath.resolve("xml-catalog.xml");
      Files.writeString(catalogPath, catalog("urn:external", "https://example.invalid/schema.xsd"));

      List<gov.niem.tools.api.validation.Test> tests =
          xmlValidationService.validateXmlCatalogArchive(catalogPath.toFile(), archivePath);

      gov.niem.tools.api.validation.Test targetTest = tests.stream()
          .filter(test -> "xml_catalog_target_resolution".equals(test.id))
          .findFirst().orElseThrow();
      assertEquals("xml_catalog_archive_escape", targetTest.results.get(0).reasonCode);
    }
    finally {
      deleteTree(archivePath);
    }
  }

  /**
   * Rejects catalog targets that point to non-schema files.
   */
  @Test
  public void rejectsNonXsdXmlCatalogTarget() throws Exception {
    Path archivePath = Files.createTempDirectory("catalog-archive-");
    try {
      Files.writeString(archivePath.resolve("readme.xml"), "<readme/>");
      Path catalogPath = archivePath.resolve("xml-catalog.xml");
      Files.writeString(catalogPath, catalog("urn:readme", "readme.xml"));

      List<gov.niem.tools.api.validation.Test> tests =
          xmlValidationService.validateXmlCatalogArchive(catalogPath.toFile(), archivePath);

      gov.niem.tools.api.validation.Test namespaceTest = tests.stream()
          .filter(test -> "xml_catalog_schema_namespace_matching".equals(test.id))
          .findFirst().orElseThrow();
      assertEquals("xml_catalog_invalid_target", namespaceTest.results.get(0).reasonCode);
    }
    finally {
      deleteTree(archivePath);
    }
  }

  /**
   * Rejects unsafe ZIP entries through the public XML Catalog ZIP validation operation.
   */
  @Test
  public void rejectsUnsafeXmlCatalogZipEntry() throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ZipOutputStream output = new ZipOutputStream(bytes)) {
      output.putNextEntry(new ZipEntry("../outside.xsd"));
      output.write("unsafe".getBytes(java.nio.charset.StandardCharsets.UTF_8));
      output.closeEntry();
      output.putNextEntry(new ZipEntry("xml-catalog.xml"));
      output.write(catalog("urn:test", "outside.xsd")
          .getBytes(java.nio.charset.StandardCharsets.UTF_8));
      output.closeEntry();
    }
    MockMultipartFile upload = new MockMultipartFile("file", "catalog.zip", "application/zip",
        bytes.toByteArray());

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> xmlValidationService.validateXmlCatalogZip(upload));
    assertTrue(exception.getReason().contains("unsafe entry path"));
  }

  /**
   * Verifies that XML validation does not resolve an external document type declaration.
   */
  @Test
  public void doesNotResolveExternalDtdDuringValidation() throws Exception {
    Path xmlPath = Files.createTempFile("validation-dtd-", ".xml");
    Path dtdPath = Files.createTempFile("validation-external-", ".dtd");
    Path xsdPath = Files.createTempFile("validation-schema-", ".xsd");
    try {
      Files.writeString(dtdPath, "<!ELEMENT root EMPTY>");
      Files.writeString(xmlPath, "<!DOCTYPE root SYSTEM '" + dtdPath.toUri() + "'><root/>");
      Files.writeString(xsdPath, "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\">"
          + "<xs:element name=\"root\"/>"
          + "</xs:schema>");

      gov.niem.tools.api.validation.Test[] tests = xmlValidationService.validateXml(
          xmlPath.toFile(), new File[] {xsdPath.toFile()});

      assertEquals(0, tests[1].countErrors());
    }
    finally {
      Files.deleteIfExists(xmlPath);
      Files.deleteIfExists(dtdPath);
      Files.deleteIfExists(xsdPath);
    }
  }

  /**
   * Rejects ZIP uploads that contain no schemas instead of invoking schema compilation with an
   * empty source set.
   */
  @Test
  public void rejectsZipWithoutSchemas() throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (@SuppressWarnings("unused")
    ZipOutputStream output = new ZipOutputStream(bytes)) {
      // Create a structurally valid but empty ZIP archive.
    }
    MockMultipartFile input = new MockMultipartFile("file", "schemas.zip",
        "application/zip", bytes.toByteArray());

    assertThrows(BadRequestException.class, () -> xmlValidationService.validateXsd(input));
  }

  /**
   * Rejects schema imports that would require network access.
   */
  @Test
  public void rejectsExternalSchemaImports() throws Exception {
    Path schemaPath = Files.createTempFile("validation-schema-", ".xsd");
    try {
      Files.writeString(schemaPath, "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\">"
          + "<xs:import namespace=\"urn:external\" "
          + "schemaLocation=\"http://example.invalid/external.xsd\"/>"
          + "</xs:schema>");

      assertThrows(LSException.class,
          () -> gov.niem.tools.api.validation.base.ValidationUtils.getSecureSchemaFactory()
              .newSchema(schemaPath.toFile()));
    }
    finally {
      Files.deleteIfExists(schemaPath);
    }
  }

  /**
   * Permits relative schema imports that remain inside an extracted archive directory.
   */
  @Test
  public void permitsSchemaImportsInsideArchiveRoot() throws Exception {
    Path archivePath = Files.createTempDirectory("schema-archive-");
    try {
      Files.writeString(archivePath.resolve("common.xsd"),
          "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\" "
              + "targetNamespace=\"urn:common\"/> ");
      Path schemaPath = archivePath.resolve("main.xsd");
      Files.writeString(schemaPath,
          "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\">"
              + "<xs:import namespace=\"urn:common\" schemaLocation=\"common.xsd\"/>"
              + "</xs:schema>");

      gov.niem.tools.api.validation.base.ValidationUtils.getSecureSchemaFactory(archivePath)
          .newSchema(schemaPath.toFile());
    }
    finally {
      Files.walk(archivePath).sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
        try {
          Files.deleteIfExists(path);
        }
        catch (IOException exception) {
          // Temporary test cleanup is best effort.
        }
      });
    }
  }

  /**
   * Rejects a relative schema import that escapes the extracted archive directory.
   */
  @Test
  public void rejectsSchemaImportsOutsideArchiveRoot() throws Exception {
    Path archivePath = Files.createTempDirectory("schema-archive-");
    Path outsideSchema = Files.createTempFile(archivePath.getParent(), "outside-schema-", ".xsd");
    try {
      Files.writeString(outsideSchema,
          "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\"/> ");
      Path schemaPath = archivePath.resolve("main.xsd");
      Files.writeString(schemaPath,
          "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\">"
              + "<xs:import schemaLocation=\"../" + outsideSchema.getFileName() + "\"/>"
              + "</xs:schema>");

      SAXException exception = assertThrows(SAXException.class,
          () -> gov.niem.tools.api.validation.base.ValidationUtils
              .getSecureSchemaFactory(archivePath).newSchema(schemaPath.toFile()));
      assertTrue(exception.getMessage().contains("schema")
          || exception.getMessage().contains("resource"));
    }
    finally {
      Files.deleteIfExists(outsideSchema);
      Files.walk(archivePath).sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
        try {
          Files.deleteIfExists(path);
        }
        catch (IOException exception) {
          // Temporary test cleanup is best effort.
        }
      });
    }
  }

  private gov.niem.tools.api.validation.Test[] testXmlValidation(File xmlFile, File xsdFile,
      int expectedXsdErrorCount, int expectedXmlErrorCount) throws SAXException, IOException {

    gov.niem.tools.api.validation.Test[] tests = xmlValidationService.validateXml(xmlFile,
        new File[] {xsdFile});

    assertEquals(2, tests.length);

    gov.niem.tools.api.validation.Test xsdTest = tests[0];
    gov.niem.tools.api.validation.Test xmlTest = tests[1];

    log.debug("{}", xsdTest);
    log.debug("{}", xmlTest);

    if (expectedXsdErrorCount == 0) {
      // Check XSD validation result for a valid XSD
      assertEquals(1, xsdTest.countPassed(), "XSD validation test should have one passing result");
      assertEquals(0, xsdTest.countErrors(), "XSD validation test should not have error results");
    }

    if (expectedXsdErrorCount > 0) {
      // XSD invalid.  XML should also return one error result.
      assertEquals(expectedXsdErrorCount, xsdTest.countErrors(),
          "An invalid XSD file should return error results.");

      assertEquals(1, xmlTest.countErrors(),
          "Validation should fail for an XML file with an invalid schema");
    }
    else if (expectedXmlErrorCount == 0) {
      // XSD valid.  For XML, expect 1 pass result, 0 error results
      assertEquals(1, xmlTest.countPassed(), "A valid XML file should have one passing result");
      assertEquals(0, xmlTest.countErrors(), "A valid XML file should have 0 error results.");
    }
    else {
      // XSD valid.  For XML, expect 0 pass results, given number of error results
      assertEquals(0, xmlTest.countPassed(), "An invalid XML file should have no passing results.");

      assertEquals(expectedXmlErrorCount, xmlTest.countErrors(),
          "An invalid XML file should have the expected number of error results");
    }

    return tests;

  }

  /**
   * Creates a minimal OASIS XML Catalog document.
   */
  private String catalog(String name, String uri) {
    return "<catalog xmlns=\"urn:oasis:names:tc:entity:xmlns:xml:catalog\">"
        + "<uri name=\"" + name + "\" uri=\"" + uri + "\"/></catalog>";
  }

  /**
   * Creates a minimal catalog containing one linked catalog.
   */
  private String nextCatalog(String path) {
    return "<catalog xmlns=\"urn:oasis:names:tc:entity:xmlns:xml:catalog\">"
        + "<nextCatalog catalog=\"" + path + "\"/></catalog>";
  }

  /**
   * Removes a temporary archive tree after an archive-local validation test.
   */
  private void deleteTree(Path root) throws IOException {
    if (root != null && Files.exists(root)) {
      try (java.util.stream.Stream<Path> paths = Files.walk(root)) {
        paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
          try {
            Files.deleteIfExists(path);
          }
          catch (IOException exception) {
            throw new RuntimeException(exception);
          }
        });
      }
    }
  }

}
