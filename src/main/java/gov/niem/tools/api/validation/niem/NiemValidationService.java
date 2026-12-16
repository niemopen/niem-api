package gov.niem.tools.api.validation.niem;

import gov.niem.tools.api.core.exceptions.BadRequestException;
import gov.niem.tools.api.core.utils.CmfUtils;
import gov.niem.tools.api.core.utils.FileUtils;
import gov.niem.tools.api.core.utils.ZipUtils;
import gov.niem.tools.api.validation.Test;
import gov.niem.tools.api.validation.TestResult;
import gov.niem.tools.api.validation.TestResult.Status;
import gov.niem.tools.api.validation.base.ValidationResourcePaths;
import gov.niem.tools.api.validation.base.ValidationUtils;
import gov.niem.tools.api.validation.niem.ndr.NdrValidationService;
import gov.niem.tools.api.validation.xml.XmlValidationService;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import javax.xml.transform.Source;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.xml.sax.SAXException;

/**
 * Validates artifacts against NIEM rules.
 */
@Service
public class NiemValidationService {

  private static final String MESSAGE_CATALOG_TEST_ID = "validate-message-catalog";
  private static final String MESSAGE_CATALOG_DESCRIPTION =
      "Validate a MPD or IEPD catalog against the NIEM message catalog schema";

  @Autowired
  XmlValidationService xmlValidationService;

  @Autowired
  NdrValidationService ndrValidationService;

  private enum Version {
    v3,
    v5;
  }

  /**
   * Validate the given zip file against NIEM message specification rules and guidance.
   */
  public List<Test> validateMessageSpecification(MultipartFile multipartFile) throws Exception {

    ValidationUtils.requireNonEmptyUpload(multipartFile);
    if (!FileUtils.getFileExtension(multipartFile).equals("zip")) {
      throw new BadRequestException("A ZIP archive is required.");
    }
    List<Test> tests = new LinkedList<Test>();

    // Unzip message specification input
    Path tempPath = ValidationUtils.createTempFolder();
    try {
      List<File> files = this.loadFiles(tempPath, multipartFile);
      List<File> xsdFiles = files.stream()
          .filter(file -> file.getName().toLowerCase(Locale.ROOT).endsWith(".xsd")).toList();

      // File[] fileArray = files.toArray(File[]::new);
      File[] xsdFileArray = xsdFiles.toArray(File[]::new);
      if (xsdFileArray.length == 0) {
        throw new BadRequestException("Message specification contains no XSD schemas");
      }

      // Check for required IEPD catalog
      MessageCatalogSelection catalogSelection = selectMessageCatalog(files);

      // Validate message catalog
      if (catalogSelection.error() == null) {
        try {
          this.testMessageCatalogValidation(tests, catalogSelection.file());
        }
        catch (SAXException exception) {
          this.failTest(tests, MESSAGE_CATALOG_TEST_ID, MESSAGE_CATALOG_DESCRIPTION,
              Status.error, "Unable to parse message catalog.",
              exception.getLocalizedMessage(), catalogSelection.file().getName());
        }
        catch (Exception exception) {
          this.failTest(tests, MESSAGE_CATALOG_TEST_ID, MESSAGE_CATALOG_DESCRIPTION,
              Status.error, "Unable to validate message catalog.",
              exception.getLocalizedMessage(), catalogSelection.file().getName());
        }
      }
      else {
        this.failTest(tests, MESSAGE_CATALOG_TEST_ID, MESSAGE_CATALOG_DESCRIPTION,
            Status.error, catalogSelection.error(),
            "Provide exactly one recognized message catalog for the submitted artifact.");
      }

      // TODO: [TEST] Validate sample instances and XSD in one step if present

      // TODO: [TEST] If no sample instances, validate XSDs only
      this.testXsdValidation(tests, xsdFileArray, tempPath);

      // Validate XML catalogs and their archive-local targets.
      List<File> xmlCatalogFiles = this.findFilenameList(files, "xml-catalog.xml");
      if (xmlCatalogFiles.size() == 1) {
        try {
          tests.addAll(this.xmlValidationService.validateXmlCatalogArchive(
              xmlCatalogFiles.get(0), tempPath));
        }
        catch (SAXException exception) {
          this.testXmlCatalogsValidation(tests, files);
        }
        catch (Exception exception) {
          this.testXmlCatalogsValidation(tests, files);
        }
      }
      else {
        this.testXmlCatalogsValidation(tests, files);
      }

      // Run NDR validation
      try {
        List<File> catalogFiles = this.findFilenameList(files, "xml-catalog.xml");
        List<Test> ndrTests;
        if (catalogFiles.size() == 1) {
          ndrTests = this.ndrValidationService.validateXsdWithNdr(xsdFiles, true,
              catalogFiles.get(0), tempPath);
        }
        else {
          ndrTests = this.ndrValidationService.validateXsdWithNdr(xsdFiles, true,
              null, tempPath);
        }
        tests.addAll(ndrTests);
      }
      catch (Exception exception) {
        this.failTest(tests, "ndr-validation",
            "Validate XML schemas against NDR conformance rules", Status.error,
            "Unable to run NDR validation.", exception.getLocalizedMessage());
      }

      // TODO: [Test] Check for required artifacts

      return tests;
    }
    finally {
      FileUtils.deleteTempDirQuietly(tempPath);
    }

  }

  /**
   * Validate the given file against NIEM message catalog rules.
   */
  public Test validateMessageCatalog(MultipartFile multipartFile) throws Exception {
    ValidationUtils.requireNonEmptyUpload(multipartFile);
    Path tempPath = ValidationUtils.createTempFolder();
    try {
      File file = FileUtils.saveFile(multipartFile, tempPath).toFile();
      try {
        return this.validateMessageCatalog(file);
      }
      catch (SAXException exception) {
        throw new BadRequestException("Unable to parse message catalog: "
            + exception.getMessage());
      }
      catch (BadRequestException exception) {
        throw exception;
      }
      catch (Exception exception) {
        throw new BadRequestException("Unable to validate message catalog: "
            + exception.getMessage());
      }
    }
    finally {
      FileUtils.deleteTempDirQuietly(tempPath);
    }
  }

  /**
   * Validate the given file against NIEM message catalog rules.
   */
  public Test validateMessageCatalog(File xmlFile)
      throws SAXException, IOException, URISyntaxException {
    Version version = this.getVersionFromMessageCatalog(xmlFile);
    String testId = MESSAGE_CATALOG_TEST_ID;
    String description = MESSAGE_CATALOG_DESCRIPTION;
    if (version == null) {
      String message = "No message catalog with a recognized name found";
      String comments = "Recognized message catalog names are mpd-catalog.xml (for version 3.0 of the IEPD specification) or iepd-catalog.xml (for version 5.0 of the IEPD specification)";
      return this.failTest(testId, description, Status.error, message, comments,
          xmlFile.getName());
    }

    String xsdPathString = ValidationResourcePaths.NIEM_MESSAGE_CATALOG + "/"
        + version.toString();
    Source[] xsdSources = ValidationUtils.getClasspathXsdSources(xsdPathString);
    Test test = xmlValidationService.validateXmlOnly(xmlFile, xsdSources, testId, description);
    return test;
  }

  /**
   * Creates a new test to record the outcome of a message catalog validation for the
   * given file and adds it to the given list of tests.
   */
  public Test testMessageCatalogValidation(List<Test> tests, File xmlFile)
      throws SAXException, IOException, URISyntaxException {
    Test test = this.validateMessageCatalog(xmlFile);
    tests.add(test);
    return test;
  }

  /**
   * Validates the given file against the CMF schemas.
   */
  public Test validateCmf(MultipartFile multipartFile) throws Exception {
    ValidationUtils.requireNonEmptyUpload(multipartFile);
    Path tempPath = ValidationUtils.createTempFolder();
    try {
      File file = FileUtils.saveFile(multipartFile, tempPath).toFile();
      try {
        return this.validateCmf(file);
      }
      catch (SAXException exception) {
        throw new BadRequestException("Unable to parse CMF XML: "
            + exception.getMessage());
      }
      catch (BadRequestException exception) {
        throw exception;
      }
      catch (Exception exception) {
        throw new BadRequestException("Unable to validate CMF XML: "
            + exception.getMessage());
      }
    }
    finally {
      FileUtils.deleteTempDirQuietly(tempPath);
    }
  }

  /**
   * Validates the given file against the CMF schemas.
   */
  public Test validateCmf(File cmfFile) throws IOException, SAXException, BadRequestException {
    CmfUtils.checkVersion(cmfFile);
    Source[] xsdSources = ValidationUtils.getClasspathXsdSources(
        ValidationResourcePaths.NIEM_CMF + "/v1.0/model.xsd");
    String description = "Validate a CMF against the NIEM Common Model Format Specification";
    Test test = xmlValidationService.validateXmlOnly(cmfFile, xsdSources,
        "validate-cmf", description);
    return test;
  }

  /**
   * Creates a test to record the outcome of a failed validation and adds it to the
   * given list of tests.
   */
  private Test failTest(List<Test> tests, String testId, String description,
      Status status, String message, String comment) {
    Test test = this.failTest(testId, description, status, message, comment, null);
    tests.add(test);
    return test;
  }

  /**
   * Creates and records a failed validation test with source-artifact provenance.
   *
   * @param tests validation tests being accumulated
   * @param testId validation test identifier
   * @param description validation test description
   * @param status result status
   * @param message bounded failure message
   * @param comment diagnostic detail
   * @param location source artifact filename
   * @return synthesized failed validation test
   */
  private Test failTest(List<Test> tests, String testId, String description,
      Status status, String message, String comment, String location) {
    Test test = this.failTest(testId, description, status, message, comment, location);
    tests.add(test);
    return test;
  }

  /**
   * Creates a test to record the outcome of a failed validation.
   */
  private Test failTest(String testId, String description, Status status,
      String message, String comment) {
    return this.failTest(testId, description, status, message, comment, null);
  }

  /**
   * Creates a failed validation test with optional source-artifact provenance.
   *
   * @param testId validation test identifier
   * @param description validation test description
   * @param status result status
   * @param message bounded failure message
   * @param comment diagnostic detail
   * @param location source artifact filename, or null for an archive-level failure
   * @return synthesized failed validation test
   */
  private Test failTest(String testId, String description, Status status,
      String message, String comment, String location) {
    Test test = new Test(testId, description);
    test.category = "validation";
    test.ran = true;
    test.status = status;
    test.severity = this.getSeverity(status);
    test.comments = message;
    test.results = new LinkedList<TestResult>();
    TestResult result = new TestResult(testId, description);
    result.testId = testId;
    result.status = status;
    result.message = message;
    result.comment = comment == null ? "" : comment;
    result.location = location == null ? "" : location;
    test.evaluationState = Test.EvaluationState.evaluated;
    result.evaluationState = test.evaluationState;
    test.results.add(result);
    return test;
  }

  /**
   * Maps a validation result status to the corresponding test severity.
   *
   * @param status validation result status
   * @return matching severity, or informational severity for non-error statuses
   */
  private Test.Severity getSeverity(Status status) {
    if (status == Status.error) {
      return Test.Severity.error;
    }
    if (status == Status.warning) {
      return Test.Severity.warning;
    }
    return Test.Severity.info;
  }

  private Version getVersionFromMessageCatalog(File messageCatalogFile) {
    if (messageCatalogFile == null) {
      return null;
    }
    String filename = messageCatalogFile.getName();
    if (filename.equals("mpd-catalog.xml")) {
      return Version.v3;
    }
    else if (filename.equals("iepd-catalog.xml")) {
      return Version.v5;
    }
    return null;
  }

  /**
   * Creates a test to record the outcome of a XML Schema validation and adds it to
   * the given list of tests.
   */
  private void testXsdValidation(List<Test> tests, File[] files, Path allowedDirectory)
      throws SAXException, IOException {
    try {
      Test test = xmlValidationService.validateXsd(files, allowedDirectory);
      tests.add(test);
    }
    catch (SAXException exception) {
      String message = "The validator encountered a fatal exception";
      this.failTest(tests, "xsd-validation", "Validate XML schemas", Status.error,
          message, exception.getLocalizedMessage());
    }
    catch (IOException exception) {
      this.failTest(tests, "xsd-validation", "Validate XML schemas", Status.error,
          "Unable to validate XML schemas.", exception.getLocalizedMessage());
    }
    catch (Exception exception) {
      this.failTest(tests, "xsd-validation", "Validate XML schemas", Status.error,
          "Unable to validate XML schemas.", exception.getLocalizedMessage());
    }

  }

  /**
   * Creates a test to record the outcome of the validation of a XML catalog and adds it
   * to the given list of tests.
   */
  void testXmlCatalogsValidation(List<Test> tests, List<File> files) throws Exception {
    List<File> catalogFiles = this.findFilenameList(files, "xml-catalog.xml");
    for (File catalogFile : catalogFiles) {
      try {
        Test test = xmlValidationService.validateXmlCatalog(catalogFile);
        tests.add(test);
      }
      catch (SAXException exception) {
        this.failTest(tests, "validate-xml-catalog",
            "Validate an XML catalog file against the OASIS specification", Status.error,
            "Unable to parse XML catalog.", exception.getLocalizedMessage(),
            catalogFile.getName());
      }
      catch (Exception exception) {
        this.failTest(tests, "validate-xml-catalog",
            "Validate an XML catalog file against the OASIS specification", Status.error,
            "Unable to validate XML catalog.", exception.getLocalizedMessage(),
            catalogFile.getName());
      }
    }
  }

  /**
   * Validates the given XML Schema or zip file against NDR rules.
   * Returns separate tests for each failed rule, with each occurrence as its own
   * result under that test.
   */
  public List<Test> validateXsdWithNdr(MultipartFile multipartFile) throws Exception {
    ValidationUtils.requireNonEmptyUpload(multipartFile);
    Path tempPath = ValidationUtils.createTempFolder();
    try {
      File inputFile = FileUtils.saveFile(multipartFile, tempPath).toFile();
      List<File> files = new ArrayList<>();
      List<File> archiveFiles = new ArrayList<>();

      String extension = FileUtils.getFileExtension(multipartFile);

      if (extension.equals("zip")) {
        // Process zip file
        try {
          ZipUtils.unzip(inputFile.toPath(), tempPath);
        }
        catch (net.lingala.zip4j.exception.ZipException exception) {
          throw new BadRequestException("Unable to parse ZIP archive: " + exception.getMessage());
        }
        List<Path> paths = FileUtils.getFilePathsFromDir(tempPath);
        archiveFiles = paths.stream().map(Path::toFile).toList();
        files = archiveFiles.stream()
            .filter(file -> file.getName().toLowerCase(Locale.ROOT).endsWith(".xsd"))
            .toList();
      }
      else if (extension.equals("xsd")) {
        // Process single XSD file
        files.add(inputFile);
        archiveFiles.add(inputFile);
      }
      else {
        throw new BadRequestException("A zip file or a XSD file is required.");
      }

      if (files.isEmpty()) {
        throw new BadRequestException("ZIP archive contains no XSD schemas");
      }

      List<File> catalogFiles = this.findFilenameList(archiveFiles, "xml-catalog.xml");
      File catalog = catalogFiles.size() == 1 ? catalogFiles.get(0) : null;
      return ndrValidationService.validateXsdWithNdr(files, true, catalog, tempPath);
    }
    finally {
      FileUtils.deleteTempDirQuietly(tempPath);
    }
  }

  // TODO: Component QA
  // public List<Test> validateProperty(Property property) {
  //   List<Test> tests = new LinkedList<Test>();

  //   if (property.getPrefix() == null) {

  //   }

  //   return tests;
  // }

  // private void componentQaResult(Test test, Status status, String message, String comment,
  //     String field, String prefix, String entity, String problemValue) {
  //   TestResult result = new TestResult(test.id, status, prefix, entity, "property",
  //       message, null, null, null, comment, problemValue);
  //   test.results.add(result);
  // }

  /**
   * Unzips the given file to the given path and returns the list of files.
   */
  private List<File> loadFiles(Path path, MultipartFile multipartFile) throws Exception {
    File inputFile = FileUtils.saveFile(multipartFile, path).toFile();
    try {
      ZipUtils.unzip(inputFile.toPath(), path);
    }
    catch (net.lingala.zip4j.exception.ZipException exception) {
      throw new BadRequestException("Unable to parse ZIP archive: " + exception.getMessage());
    }

    List<Path> paths = FileUtils.getFilePathsFromDir(path);
    List<File> files = paths.stream().map(Path::toFile).toList();
    return files;
  }

  /**
   * Selects one recognized message catalog without silently resolving ambiguity.
   *
   * @param files files extracted from the submitted artifact
   * @return selected catalog or a validation error describing an ambiguous selection
   */
  static MessageCatalogSelection selectMessageCatalog(List<File> files) {
    List<File> mpdCatalogs = findFilenameList(files, "mpd-catalog.xml");
    List<File> iepdCatalogs = findFilenameList(files, "iepd-catalog.xml");

    if (mpdCatalogs.size() > 1) {
      return new MessageCatalogSelection(null,
          "Multiple mpd-catalog.xml files were found");
    }
    if (iepdCatalogs.size() > 1) {
      return new MessageCatalogSelection(null,
          "Multiple iepd-catalog.xml files were found");
    }
    if (!mpdCatalogs.isEmpty() && !iepdCatalogs.isEmpty()) {
      return new MessageCatalogSelection(null,
          "Both mpd-catalog.xml and iepd-catalog.xml were found");
    }
    if (!mpdCatalogs.isEmpty()) {
      return new MessageCatalogSelection(mpdCatalogs.get(0), null);
    }
    if (!iepdCatalogs.isEmpty()) {
      return new MessageCatalogSelection(iepdCatalogs.get(0), null);
    }
    return new MessageCatalogSelection(null, "No recognized message catalog was found");
  }

  /**
   * Finds all files in the given list of files with the given filename.
   */
  private static List<File> findFilenameList(List<File> files, String filename) {
    return files.stream()
        .filter(File::isFile)
        .filter(file -> file.getName().equals(filename))
        .sorted(Comparator.comparing(file -> file.toPath().toAbsolutePath().normalize().toString()))
        .toList();
  }

  /**
   * Captures the result of message-catalog selection.
   */
  record MessageCatalogSelection(File file, String error) {
  }


}
