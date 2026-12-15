package gov.niem.tools.api.validation.xml;

import gov.niem.tools.api.core.exceptions.BadRequestException;
import gov.niem.tools.api.core.utils.FileUtils;
import gov.niem.tools.api.core.utils.ZipUtils;
import gov.niem.tools.api.validation.Test;
import gov.niem.tools.api.validation.TestResult;
import gov.niem.tools.api.validation.TestResult.Status;
import gov.niem.tools.api.validation.base.ValidationResourcePaths;
import gov.niem.tools.api.validation.base.ValidationUtils;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.xml.transform.Source;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;
import lombok.extern.log4j.Log4j2;
import net.lingala.zip4j.exception.ZipException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * Validate XML files against XML schemas.
 */
@Log4j2
@Service
public class XmlValidationService {

  /**
   * Validate the given XML schema files against the W3C XML Schema specification.
   */
  public Test validateXsd(File[] xsdFiles) throws SAXException, IOException {
    return this.validateXsd(xsdFiles, null);
  }

  /**
   * Validates XSD files with an optional extracted-archive resource boundary.
   *
   * @param xsdFiles schema files to validate
   * @param allowedDirectory directory that imported schemas must remain below, or null for normal
   *     local-resource validation
   * @return schema validation results
   * @throws SAXException when schema parsing or compilation fails
   * @throws IOException when a schema cannot be read
   */
  private Test validateXsd(File[] xsdFiles, Path allowedDirectory)
      throws SAXException, IOException {

    // Setup
    SchemaFactory schemaFactory = this.getSchemaFactory(xsdFiles, allowedDirectory);

    // Creating a schema validates the converted input files.
    Source[] sources = this.convertFilesToSource(xsdFiles);
    schemaFactory.newSchema(sources);

    return this.endXsdTest(schemaFactory);
  }

  /**
   * Runs XML schema validation on a single XSD file or a zip file of XSDs.
   */
  public Test validateXsd(MultipartFile multipartFile) throws Exception {
    ValidationUtils.requireNonEmptyUpload(multipartFile);
    Path tempFolder = ValidationUtils.createTempFolder();
    try {
      File inputFile = FileUtils.saveFile(multipartFile, tempFolder).toFile();
      String extension = FileUtils.getFileExtension(multipartFile);
      if (extension.equals("xsd")) {
        File[] files = {inputFile};
        try {
          return this.validateXsd(files);
        }
        catch (SAXException exception) {
          throw new BadRequestException("Unable to parse XML schema: "
              + exception.getMessage());
        }
        catch (BadRequestException exception) {
          throw exception;
        }
        catch (Exception exception) {
          throw new BadRequestException("Unable to validate XML schema: "
              + exception.getMessage());
        }
      }
      else if (extension.equals("zip")) {
        try {
          return this.validateXsdZip(inputFile);
        }
        catch (SAXException exception) {
          throw new BadRequestException("Unable to parse XML schema: "
              + exception.getMessage());
        }
        catch (BadRequestException exception) {
          throw exception;
        }
        catch (Exception exception) {
          throw new BadRequestException("Unable to validate XML schema: "
              + exception.getMessage());
        }
      }
      else {
        throw new BadRequestException("A zip file or a XSD file is required.");
      }
    }
    finally {
      FileUtils.deleteTempDirQuietly(tempFolder);
    }
  }

  /**
   * Validate the XSD files from the given zip file against the W3C XML Schema specification.
   *
   * @todo: Unknown file lock prevents temporary folder from being deleted.
   */
  public Test validateXsdZip(File zipFile) throws Exception {

    // Unzip the file to a temporary folder
    Path tempPath = ValidationUtils.createTempFolder();
    try {
      try {
        ZipUtils.unzip(zipFile.toPath(), tempPath);
      }
      catch (ZipException exception) {
        throw new BadRequestException("Unable to parse ZIP archive: " + exception.getMessage());
      }

      // Get each .xsd file
      File[] files = FileUtils.getFileArrayFromDirWithExtension(tempPath, ".xsd");
      if (files.length == 0) {
        throw new BadRequestException("ZIP archive contains no XSD schemas");
      }

      // Run XSD validation
      return this.validateXsd(files, tempPath);
    }
    finally {
      FileUtils.deleteTempDirQuietly(tempPath);
    }
  }

  /**
   * Validate an XML file against the given XML schemas.
   * Returns early with validation errors if the given XML schemas do not validate.
   */
  public Test validateXmlOnly(File xmlFile, File[] xsdFiles, String testId, String description)
      throws SAXException, IOException {
    Test test = this.validateXmlOnly(xmlFile, xsdFiles);
    test.id = testId;
    test.description = description;
    return test;
  }

  /**
   * Validate an XML file against the given XML schemas.
   * Returns early with validation errors if the given XML schemas do not validate.
   */
  public Test validateXmlOnly(File xmlFile, File[] xsdFiles) throws SAXException, IOException {
    Test[] tests = this.validateXml(xmlFile, xsdFiles);
    return this.getXmlTest(tests);
  }

  /**
   * Validate an XML file against the given XML schemas.
   * Returns early with validation errors if the given XML schemas do not validate.
   */
  public Test validateXmlOnly(File xmlFile, Source[] xsdSources, String testId, String description)
      throws SAXException, IOException {

    SchemaFactory schemaFactory = ValidationUtils.getSecureSchemaFactory();
    Schema schema = schemaFactory.newSchema(xsdSources);

    Test xmlTest = this.createTest(testId, description);

    Validator validator = schema.newValidator();
    XmlNodeMap xmlNodeMap = new XmlNodeMap();
    XmlErrorHandler xmlErrorHandler = new XmlErrorHandler(new File[] {xmlFile},
        xmlNodeMap, xmlTest);
    validator.setErrorHandler(xmlErrorHandler);

    // Prepare the XML input files and validate
    Source xmlSource = ValidationUtils.getSecureXmlSource(xmlFile);
    validator.validate(xmlSource);

    this.endXmlTest(xmlErrorHandler);
    return xmlTest;
  }

  /**
   * Validate an XML file against the given XML schemas.
   * Returns early with validation errors if the given XML schemas do not validate.
   */
  public Test[] validateXml(File xmlFile, File[] xsdFiles) throws SAXException, IOException {

    // Setup.  Start with XSD validation test.
    SchemaFactory schemaFactory = this.getSchemaFactory(xsdFiles, null);
    Test xsdTest = this.getXsdTest(schemaFactory);
    Source[] xsdSources = this.convertFilesToSource(xsdFiles);

    // Creating a schema validates the converted input files
    Schema schema = schemaFactory.newSchema(xsdSources);

    // Finalize XSD validation test
    this.endXsdTest(schemaFactory);

    Test xmlTest = this.createTest("validate-xml", "Validate XML files against XML schemas");

    // Return test early if schemas did not validate
    if (xsdTest.status == Status.error) {
      TestResult result = new TestResult(xmlTest.id);
      result.message = "XML validation did not run because given XML schemas had validation errors";
      result.comment = "";
      result.location = XmlValidationUtils.getRelativePath(xmlFile.getCanonicalPath());
      result.status = Status.error;

      xmlTest.status = Status.error;
      xmlTest.severity = Test.Severity.error;
      xmlTest.markInsufficientInformation("xml_schema_unavailable");
      result.evaluationState = xmlTest.evaluationState;
      result.reasonCode = xmlTest.reasonCode;
      xmlTest.category = "validation";
      xmlTest.results.add(result);
      xmlTest.comments = result.message;
      return new Test[] {xsdTest, xmlTest};
    }

    // Switch to a new XML validation test and build the XML validator.
    Validator validator = schema.newValidator();
    XmlNodeMap xmlNodeMap = new XmlNodeMap();
    XmlErrorHandler xmlErrorHandler = new XmlErrorHandler(new File[] {xmlFile},
        xmlNodeMap, xmlTest);
    validator.setErrorHandler(xmlErrorHandler);

    // Prepare the XML input files and validate
    Source xmlSource = ValidationUtils.getSecureXmlSource(xmlFile);
    validator.validate(xmlSource);

    this.endXmlTest(xmlErrorHandler);
    return new Test[] {xsdTest, xmlTest};
  }

  /**
   * Validate the given XML file with the given XSD (single file) or XSD zipfile.
   */
  public Test[] validateXml(MultipartFile multipartXmlFile, MultipartFile multipartXsdFile)
      throws Exception {
    ValidationUtils.requireNonEmptyUpload(multipartXmlFile);
    ValidationUtils.requireNonEmptyUpload(multipartXsdFile);
    Path tempPath = ValidationUtils.createTempFolder();
    try {
      File xmlFile = FileUtils.saveFile(multipartXmlFile, tempPath).toFile();
      File xsdFile = FileUtils.saveFile(multipartXsdFile, tempPath).toFile();

      File[] files;

      String extension = FileUtils.getFileExtension(multipartXsdFile);
      if (extension.equals("xsd")) {
        // XSD input was a single .xsd file
        files = new File[]{xsdFile};
      }
      else if (extension.equals("zip")) {
        // XSD input was a zip file with multiple .xsd files
        try {
          ZipUtils.unzip(xsdFile.toPath(), tempPath);
        }
        catch (ZipException exception) {
          throw new BadRequestException("Unable to parse ZIP archive: " + exception.getMessage());
        }
        files = FileUtils.getFileArrayFromDirWithExtension(tempPath, ".xsd");
      }
      else {
        throw new BadRequestException("A zip file or a XSD file is required.");
      }

      if (files.length == 0) {
        throw new BadRequestException("ZIP archive contains no XSD schemas");
      }

      try {
        return this.validateXml(xmlFile, files);
      }
      catch (SAXException exception) {
        throw new BadRequestException("Unable to parse XML or XML schema input: "
            + exception.getMessage());
      }
      catch (BadRequestException exception) {
        throw exception;
      }
      catch (Exception exception) {
        throw new BadRequestException("Unable to validate XML or XML schema input: "
            + exception.getMessage());
      }
    }
    finally {
      FileUtils.deleteTempDirQuietly(tempPath);
    }

  }

  /**
   * Validate the given XML file with the OASIS schema for XML catalogs.
   */
  public Test validateXmlCatalog(MultipartFile xml) throws Exception {
    ValidationUtils.requireNonEmptyUpload(xml);
    Path tempPath = ValidationUtils.createTempFolder();
    try {
      File xmlFile = FileUtils.saveFile(xml, tempPath).toFile();
      try {
        return this.validateXmlCatalog(xmlFile);
      }
      catch (SAXException exception) {
        throw new BadRequestException("Unable to parse XML catalog: "
            + exception.getMessage());
      }
      catch (BadRequestException exception) {
        throw exception;
      }
      catch (Exception exception) {
        throw new BadRequestException("Unable to validate XML catalog: "
            + exception.getMessage());
      }
    }
    finally {
      FileUtils.deleteTempDirQuietly(tempPath);
    }

  }

  /**
   * Validate the given XML file with the OASIS schema for XML catalogs.
   */
  public Test validateXmlCatalog(File xmlFile) throws Exception {
    Path tempPath = ValidationUtils.createTempFolder();
    try {
      File xsdFile = ValidationUtils.convertClassPathResourceToFile(tempPath,
          ValidationResourcePaths.XML_CATALOG_SCHEMA, "catalog.xsd");

      // Validation should return two results: XSD validation and XML validation
      Test[] resultTests = this.validateXml(xmlFile, new File[] {xsdFile});

      // Only return the result for the user's catalog file.
      return this.getXmlTest(resultTests, "validate-xml-catalog",
          "Validate an XML catalog file against the OASIS specification");
    }
    finally {
      FileUtils.deleteTempDirQuietly(tempPath);
    }
  }

  /**
   * Creates the archive-dependent XML Catalog checks for a standalone catalog request.
   *
   * <p>The structural catalog check remains evaluated by {@link #validateXmlCatalog(File)};
   * these checks explicitly record that archive resolution was unavailable rather than treating
   * the absent archive as a catalog failure.
   *
   * @return archive checks with insufficient-information state
   */
  public List<Test> createUnavailableXmlCatalogChecks() {
    String[] checks = {
      "xml_catalog_target_resolution",
      "xml_catalog_next_catalog_resolution",
      "xml_catalog_schema_namespace_matching",
      "xml_catalog_schema_coverage"
    };
    List<Test> tests = new LinkedList<>();
    for (String testId : checks) {
      Test test = this.createTest(testId, "Validate XML Catalog archive resources");
      test.status = Status.unset;
      TestResult result = new TestResult(testId);
      result.status = Status.unset;
      test.results.add(result);
      test.comments = "XML Catalog archive resources were not provided.";
      test.markInsufficientInformation("xml_catalog_unavailable");
      result.message = test.comments;
      tests.add(test);
    }
    return tests;
  }

  /**
   * Validates an XSD ZIP containing an XML Catalog and performs archive-local catalog checks.
   *
   * @param upload ZIP containing schemas and an XML Catalog
   * @return structural, path, namespace, and coverage checks
   * @throws Exception when the upload cannot be extracted or inspected
   */
  public List<Test> validateXmlCatalogZip(MultipartFile upload) throws Exception {
    ValidationUtils.requireNonEmptyUpload(upload);
    if (!"zip".equals(FileUtils.getFileExtension(upload))) {
      throw new BadRequestException("An XML Catalog ZIP archive is required.");
    }
    Path tempPath = ValidationUtils.createTempFolder();
    try {
      Path zipPath = FileUtils.saveFile(upload, tempPath);
      Path archivePath = tempPath.resolve("archive");
      ZipUtils.unzip(zipPath, archivePath);
      List<Path> catalogs = FileUtils.getFilePathsFromDirWithFilename(archivePath,
          "xml-catalog.xml");
      if (catalogs.size() != 1) {
        throw new BadRequestException("ZIP archive must contain exactly one xml-catalog.xml");
      }
      return this.validateXmlCatalogArchive(catalogs.get(0).toFile(), archivePath);
    }
    catch (SAXException exception) {
      throw new BadRequestException("Unable to parse XML catalog: " + exception.getMessage());
    }
    catch (BadRequestException exception) {
      throw exception;
    }
    catch (Exception exception) {
      throw new BadRequestException("Unable to validate XML catalog: " + exception.getMessage());
    }
    finally {
      FileUtils.deleteTempDirQuietly(tempPath);
    }
  }

  /**
   * Validates an extracted XML catalog and its archive-local resources.
   *
   * @param rootCatalog selected XML Catalog entry point
   * @param archivePath root directory containing the extracted archive
   * @return structural, path, namespace, and coverage checks
   * @throws Exception when the catalog cannot be parsed or inspected
   */
  public List<Test> validateXmlCatalogArchive(File rootCatalog, Path archivePath)
      throws Exception {
    if (rootCatalog == null || archivePath == null) {
      throw new BadRequestException("XML Catalog and archive path are required.");
    }
    Path normalizedArchive = archivePath.toAbsolutePath().normalize();
    Path normalizedRootCatalog = rootCatalog.toPath().toAbsolutePath().normalize();
    if (!Files.isDirectory(normalizedArchive) || !Files.isRegularFile(normalizedRootCatalog)
        || !normalizedRootCatalog.startsWith(normalizedArchive)) {
      throw new BadRequestException("XML Catalog must be located inside the archive.");
    }
    List<Test> tests = new LinkedList<>();
    tests.add(this.validateXmlCatalog(normalizedRootCatalog.toFile()));

    Test targetTest = this.createArchiveCatalogTest("xml_catalog_target_resolution",
        "Validate XML Catalog schema targets");
    Test nextCatalogTest = this.createArchiveCatalogTest("xml_catalog_next_catalog_resolution",
        "Validate XML Catalog linked catalogs");
    Test namespaceTest = this.createArchiveCatalogTest("xml_catalog_schema_namespace_matching",
        "Validate XML Catalog schema namespaces");
    Test coverageTest = this.createArchiveCatalogTest("xml_catalog_schema_coverage",
        "Report schemas omitted from the XML Catalog");
    Map<String, Path> mappings = new java.util.LinkedHashMap<>();
    Set<Path> reachableSchemas = new HashSet<>();
    Set<Path> visitedCatalogs = new HashSet<>();
    this.inspectCatalog(normalizedRootCatalog, normalizedArchive, visitedCatalogs, mappings,
        reachableSchemas, targetTest, nextCatalogTest, namespaceTest);

    List<Path> schemaPaths = FileUtils.getFilePathsFromDirWithExtension(normalizedArchive, ".xsd");
    for (Path schemaPath : schemaPaths) {
      if (!reachableSchemas.contains(schemaPath.toAbsolutePath().normalize())) {
        TestResult result = new TestResult(coverageTest.id);
        result.status = Status.info;
        result.message = "Schema is not directly mapped by the supplied XML Catalog.";
        result.location = this.archiveRelativePath(normalizedArchive, schemaPath);
        result.evaluationState = Test.EvaluationState.evaluated;
        result.reasonCode = "xml_catalog_schema_omission";
        coverageTest.results.add(result);
      }
    }
    if (coverageTest.results.isEmpty()) {
      this.addPassedArchiveResult(coverageTest, normalizedRootCatalog.getFileName().toString());
    }
    else {
      coverageTest.status = Status.info;
      coverageTest.severity = Test.Severity.info;
      coverageTest.comments = "XML Catalog schema coverage includes informational omissions.";
      coverageTest.endTest();
    }
    this.finishArchiveTest(targetTest, "XML Catalog schema targets validated");
    this.finishArchiveTest(nextCatalogTest, "XML Catalog linked catalogs validated");
    this.finishArchiveTest(namespaceTest, "XML Catalog schema namespaces validated");
    tests.add(targetTest);
    tests.add(nextCatalogTest);
    tests.add(namespaceTest);
    tests.add(coverageTest);
    return tests;
  }

  /**
   * Recursively inspects supported catalog URI and nextCatalog entries.
   */
  private void inspectCatalog(Path catalogPath, Path archivePath, Set<Path> visitedCatalogs,
      Map<String, Path> mappings, Set<Path> reachableSchemas, Test targetTest,
      Test nextCatalogTest, Test namespaceTest) throws Exception {
    Path normalizedCatalog = catalogPath.toAbsolutePath().normalize();
    if (!visitedCatalogs.add(normalizedCatalog)) {
      this.addArchiveError(nextCatalogTest, "XML Catalog cycle detected.",
          this.archiveRelativePath(archivePath, normalizedCatalog), "xml_catalog_cycle");
      return;
    }
    Document document = ValidationUtils.getSecureCatalogDocument(normalizedCatalog.toFile());
    NodeList uriNodes = document.getElementsByTagNameNS(
        "urn:oasis:names:tc:entity:xmlns:xml:catalog", "uri");
    for (int index = 0; index < uriNodes.getLength(); index++) {
      Element uri = (Element) uriNodes.item(index);
      final String name = uri.getAttribute("name");
      String value = uri.getAttribute("uri");
      Path target = this.resolveArchiveTarget(normalizedCatalog, value, archivePath);
      if (target == null || !Files.isRegularFile(target)) {
        this.addArchiveError(targetTest, "XML Catalog target is missing or unsafe.", value,
            target == null ? "xml_catalog_archive_escape" : "xml_catalog_missing_target");
        continue;
      }
      if (!target.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".xsd")) {
        this.addArchiveError(namespaceTest, "XML Catalog target is not an XSD schema.", value,
            "xml_catalog_invalid_target");
        continue;
      }
      reachableSchemas.add(target.toAbsolutePath().normalize());
      Path previous = mappings.putIfAbsent(name, target);
      if (previous != null && !previous.equals(target)) {
        this.addArchiveError(targetTest, "XML Catalog namespace has multiple targets.", name,
            "xml_catalog_ambiguous_target");
      }
      try {
        Document schema = ValidationUtils.getDocument(target.toFile());
        String namespace = schema.getDocumentElement().getAttribute("targetNamespace");
        if (!name.equals(namespace)) {
          this.addArchiveError(namespaceTest, "XML Catalog target namespace does not match.",
              this.archiveRelativePath(archivePath, target), "xml_catalog_namespace_mismatch");
        }
      }
      catch (Exception exception) {
        this.addArchiveError(namespaceTest, "XML Catalog target is not a readable XSD.", value,
            "xml_catalog_invalid_target");
      }
    }
    NodeList nextNodes = document.getElementsByTagNameNS(
        "urn:oasis:names:tc:entity:xmlns:xml:catalog", "nextCatalog");
    for (int index = 0; index < nextNodes.getLength(); index++) {
      Element nextCatalog = (Element) nextNodes.item(index);
      String value = nextCatalog.getAttribute("catalog");
      Path target = this.resolveArchiveTarget(normalizedCatalog, value, archivePath);
      if (target == null || !Files.isRegularFile(target)) {
        this.addArchiveError(nextCatalogTest, "Linked XML Catalog is missing or unsafe.", value,
            target == null ? "xml_catalog_archive_escape" : "xml_catalog_missing_catalog");
        continue;
      }
      this.inspectCatalog(target, archivePath, visitedCatalogs, mappings, reachableSchemas,
          targetTest, nextCatalogTest, namespaceTest);
    }
  }

  /**
   * Resolves a relative catalog path within the extracted archive.
   */
  private Path resolveArchiveTarget(Path catalogPath, String value, Path archivePath) {
    try {
      URI uri = URI.create(value);
      if (uri.isAbsolute() || value.startsWith("/")) {
        return null;
      }
      Path target = catalogPath.getParent().resolve(value.replace('\\', '/')).normalize();
      return target.startsWith(archivePath.toAbsolutePath().normalize()) ? target : null;
    }
    catch (IllegalArgumentException exception) {
      return null;
    }
  }

  /**
   * Creates an archive check with an unset result collection.
   */
  private Test createArchiveCatalogTest(String id, String description) {
    Test test = this.createTest(id, description);
    test.startTest();
    return test;
  }

  /**
   * Records an archive-level catalog diagnostic.
   */
  private void addArchiveError(Test test, String message, String location, String reasonCode) {
    TestResult result = new TestResult(test.id);
    result.status = Status.error;
    result.message = message;
    result.location = location;
    result.evaluationState = Test.EvaluationState.evaluated;
    result.reasonCode = reasonCode;
    test.results.add(result);
  }

  /**
   * Adds a successful result to an archive check.
   */
  private void addPassedArchiveResult(Test test, String location) {
    TestResult result = new TestResult(test.id);
    result.status = Status.passed;
    result.location = location;
    result.evaluationState = Test.EvaluationState.evaluated;
    test.results.add(result);
  }

  /**
   * Finalizes an archive check and summarizes its diagnostics.
   */
  private void finishArchiveTest(Test test, String successMessage) {
    if (test.results.isEmpty()) {
      this.addPassedArchiveResult(test, "");
    }
    if (test.countErrors() > 0) {
      test.status = Status.error;
      test.severity = Test.Severity.error;
      test.comments = "XML Catalog validation failed";
    }
    else {
      test.status = Status.passed;
      test.severity = Test.Severity.info;
      test.comments = successMessage;
    }
    test.endTest();
  }

  /**
   * Returns a stable archive-relative path for a diagnostic location.
   */
  private String archiveRelativePath(Path archivePath, Path path) {
    return archivePath.toAbsolutePath().normalize().relativize(path.toAbsolutePath().normalize())
        .toString().replace('\\', '/');
  }


  /**
   * Assumes array with a XSD validation test and a XML validation test.
   * Returns the XML validation test or null.
   */
  private Test getXmlTest(Test[] tests) {
    if (tests != null && tests.length == 2) {
      return tests[1];
    }
    return null;
  }

  /**
   * Assumes array with a XSD validation test and a XML validation test.
   * Returns the XML validation test or null.
   */
  private Test getXmlTest(Test[] tests, String testId, String description) {
    Test xmlTest = this.getXmlTest(tests);
    if (xmlTest == null) {
      return null;
    }
    xmlTest.id = testId;
    xmlTest.description = description;
    if (xmlTest.results != null) {
      for (TestResult result : xmlTest.results) {
        if (result != null) {
          result.testId = testId;
        }
      }
    }
    return xmlTest;
  }

  /**
   * Returns a SchemaFactory with a custom error handler that catches and logs
   * all exception if possible instead of exiting on the first encountered exception.
   */
  private SchemaFactory getSchemaFactory(File[] xsdFiles, Path allowedDirectory)
      throws IOException, SAXException {
    SchemaFactory schemaFactory = ValidationUtils.getSecureSchemaFactory(allowedDirectory);

    XsdNodeMap xsdNodeMap = new XsdNodeMap();

    // Set up a custom error handler in order to catch and log all exceptions
    // instead of throwing a SAXException on the first exception encountered.
    Test xsdTest = this.createXsdTest();
    XmlErrorHandler xmlErrorHandler = new XmlErrorHandler(xsdFiles, xsdNodeMap, xsdTest);
    schemaFactory.setErrorHandler(xmlErrorHandler);

    return schemaFactory;
  }

  private XmlErrorHandler getXsdErrorHandler(SchemaFactory schemaFactory) {
    return (XmlErrorHandler) schemaFactory.getErrorHandler();
  }

  private Test createTest(String id, String description) {
    Test test = new Test(id, description);
    test.results = new LinkedList<>();
    test.category = "validation";
    return test;
  }

  /**
   * Gets a new XML Schema validation test.
   */
  private Test createXsdTest() {
    return this.createTest("validate-xsd",
        "Validate XML schema files against the W3C specification");
  }

  private Test getXsdTest(SchemaFactory schemaFactory) {
    return this.getXsdErrorHandler(schemaFactory).getTest();
  }

  /**
   * Convert the given XML files into an array of Source objects to be used
   * by the validator.
   */
  private Source[] convertFilesToSource(File[] xmlFiles) throws IOException {

    Source[] sources = new Source[xmlFiles.length];
    int i = 0;

    // Use file-backed sources so local imports can be resolved without retaining open streams.
    for (File xmlFile : xmlFiles) {
      sources[i++] = new StreamSource(xmlFile);
    }

    return sources;

  }

  /**
   * Stops the test run clock and returns the test with finalized results.
   */
  private Test endXsdTest(SchemaFactory schemaFactory) {
    XmlErrorHandler xsdErrorHandler = this.getXsdErrorHandler(schemaFactory);
    return xsdErrorHandler.endTest();
  }

  private Test endXmlTest(XmlErrorHandler xmlErrorHandler) {
    return xmlErrorHandler.endTest();
  }

  /**
   * Log XML validation test results to the console.
   */
  public void logTestResults(Test test) {
    log.info("TEST {}: {}", test.id, test.description);
    log.info("  {} errors.  {}  Ran in {} secs.", test.countErrors(), test.comments, test.runtime);

    for (TestResult result : test.results) {
      log.error("{}: {}", result.status, result.message);
      log.error("  {}", result.location);
      log.error("  line:{} col:{} - {} '{}'", result.line,
          result.column, result.entityCategory, result.entity);
    }
  }

}
