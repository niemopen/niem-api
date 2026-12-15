package gov.niem.tools.api.validation.xml;

import gov.niem.tools.api.validation.Test;
import gov.niem.tools.api.validation.Test.Severity;
import gov.niem.tools.api.validation.TestResult;
import gov.niem.tools.api.validation.TestResult.Status;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import lombok.Getter;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

/**
 * Custom error handler to catch and log SAX exceptions.  This overrides the default
 * exception handler which would stop validation on the first exception encountered.
 */
public class XmlErrorHandler implements ErrorHandler {

  private List<SAXParseException> exceptions;

  private HashMap<String, XmlNodeMap> fileMap = new HashMap<>();

  private String lastRelativePath = "";

  private boolean finalized;

  private TestResult passedResult;

  @Getter
  private Test test;

  /**
   * Creates the custom XML error handler.
   *
   * <p>For each given file, builds the XML or XSD node map, mapping names to line numbers.
   *
   * @param files - XML files to use to look up component names based on exception line numbers
   * @param nodeMapTemplate - Empty XML or XSD node map
   * @param test - The test object in which to record information about validation errors
   */
  public XmlErrorHandler(File[] files, XmlNodeMap nodeMapTemplate, Test test) throws IOException {
    this.exceptions = new ArrayList<>();
    this.test = test;

    this.initTest();

    for (File file : files) {
      XmlNodeMap nodeMap = nodeMapTemplate.create();
      nodeMap.load(file);
      String key = XmlValidationUtils.getRelativePath(file.getCanonicalPath());
      this.fileMap.put(key, nodeMap);

      if (files.length == 1) {
        this.lastRelativePath = key;
      }
    }

  }

  /**
   * Initializes the test results with a new linked list and starts the test run clock.
   */
  private void initTest() {
    this.test.results = new LinkedList<>();
    this.finalized = false;
    this.passedResult = null;
    this.test.startTest();
  }

  public List<SAXParseException> getExceptions() {
    return exceptions;
  }

  /**
   * Stop the test run clock and summarize the test status in the comments.
   */
  public Test endTest() {
    if (this.finalized) {
      return this.test;
    }

    if (this.exceptions.size() == 0) {
      // Log that the validation test passed successfully
      this.test.comments = "Validation succeeded";
      this.test.severity = Severity.info;
      this.test.status = Status.passed;

      TestResult result = new TestResult(this.test.id);
      result.status = Status.passed;
      result.message = "";
      result.location = this.lastRelativePath;
      result.line = "";
      result.column = "";
      result.entity = "";
      result.entityCategory = "";
      result.comment = "";
      this.test.results.add(result);
      this.passedResult = result;
    }
    else if (this.test.countErrors() > 0) {
      this.test.severity = Severity.error;
      this.test.status = Status.error;
      this.test.comments = "Validation failed";
    }
    else if (this.test.countWarnings() > 0) {
      this.test.severity = Severity.warning;
      this.test.status = Status.warning;
      this.test.comments = "Validation encountered warnings";
    }
    this.test.endTest();
    this.finalized = true;
    return this.test;
  }

  /**
   * Reopens a finalized test when a late parser diagnostic arrives.
   */
  private void reopenForDiagnostic() {
    if (!this.finalized) {
      return;
    }
    this.finalized = false;
    if (this.passedResult != null) {
      this.test.results.removeIf(result -> result == this.passedResult);
      this.passedResult = null;
    }
    this.test.ran = false;
    this.test.runtime = 0F;
    this.test.status = Status.unset;
    this.test.severity = null;
    this.test.comments = null;
  }

  private void logIssue(TestResult.Status status, SAXParseException exception)  {
    this.reopenForDiagnostic();
    TestResult result = new TestResult(this.test.id);
    result.status = status;
    result.message = exception.getLocalizedMessage() == null
        ? "" : exception.getLocalizedMessage();
    result.comment = "";
    int line = exception.getLineNumber();
    int column = exception.getColumnNumber();
    if (line < 0) {
      result.setLine("n/a");
    }
    else {
      result.setLine(line);
    }
    if (column < 0) {
      result.setColumn("n/a");
    }
    else {
      result.setColumn(column);
    }
    result.testId = this.test.id;

    try {
      String systemId = exception.getSystemId();
      if (systemId == null || systemId.isBlank()) {
        // A single input gives us safe provenance even when the parser omits its system ID.
        result.location = this.lastRelativePath;
      }
      else {
        String relativePath = XmlValidationUtils.getRelativePath(systemId);
        result.location = relativePath;
      }
    }
    catch (IOException ioException) {
      String systemId = exception.getSystemId();
      result.location = systemId == null ? "" : systemId.replaceFirst("file:/", "");
    }

    XmlNodeMap nodeMap = this.fileMap.get(result.location);
    if (nodeMap != null) {
      XmlNode node = nodeMap.get(exception.getLineNumber());
      if (node != null) {
        result.entityCategory = node.style;
        result.entity = node.name;
      }
    }

    this.test.results.add(result);
  }

  @Override
  public void warning(SAXParseException exception) throws SAXException {
    this.exceptions.add(exception);
    this.logIssue(TestResult.Status.warning, exception);
  }

  @Override
  public void error(SAXParseException exception) throws SAXException {
    this.exceptions.add(exception);
    this.logIssue(TestResult.Status.error, exception);
  }

  @Override
  public void fatalError(SAXParseException exception) throws SAXException {
    this.exceptions.add(exception);
    this.logIssue(TestResult.Status.error, exception);
  }

}
