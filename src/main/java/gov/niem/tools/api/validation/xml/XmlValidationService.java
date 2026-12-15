package gov.niem.tools.api.validation.xml;

import gov.niem.tools.api.core.exceptions.BadRequestException;
import gov.niem.tools.api.core.utils.FileUtils;
import gov.niem.tools.api.core.utils.ZipUtils;
import gov.niem.tools.api.validation.Test;
import gov.niem.tools.api.validation.TestResult;
import gov.niem.tools.api.validation.TestResult.Status;
import gov.niem.tools.api.validation.ValidationUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedList;
import javax.xml.transform.Source;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;
import lombok.extern.log4j.Log4j2;
import net.lingala.zip4j.exception.ZipException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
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

    // Setup
    SchemaFactory schemaFactory = this.getSchemaFactory(xsdFiles);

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
      return this.validateXsd(files);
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
    SchemaFactory schemaFactory = this.getSchemaFactory(xsdFiles);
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
      xmlTest.ran = false;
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
          "validation/catalog.xsd", "catalog.xsd");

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
  private SchemaFactory getSchemaFactory(File[] xsdFiles) throws IOException, SAXException {
    SchemaFactory schemaFactory = ValidationUtils.getSecureSchemaFactory();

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
