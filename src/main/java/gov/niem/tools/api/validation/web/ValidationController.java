package gov.niem.tools.api.validation.web;

import gov.niem.tools.api.db.property.Property;
import gov.niem.tools.api.db.type.Type;
import gov.niem.tools.api.validation.Test;
import gov.niem.tools.api.validation.TestReport;
import gov.niem.tools.api.validation.TestReport.ResultsFormat;
import gov.niem.tools.api.validation.TestResult;
import gov.niem.tools.api.validation.base.ValidationService;
import gov.niem.tools.api.validation.niem.NiemValidationService;
import gov.niem.tools.api.validation.xml.XmlValidationService;

import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * REST controller for validation.
 */
@RestController
@RequestMapping(value = "/validation", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
@Tag(name = "Validation", description = "Validate models and artifacts.")
@ApiResponse(responseCode = "200", description = "Success", content = {
  @Content(mediaType = "application/json"),
  @Content(mediaType = "text/csv"),
})
@ApiResponse(responseCode = "400", description = "Bad Request", content = @Content)
@ApiResponse(responseCode = "415", description = "Unsupported Media Type", content = @Content)
@ApiResponse(responseCode = "500", description = "Error", content = @Content)
public class ValidationController {

  @Autowired
  ValidationService validationService;

  @Autowired
  XmlValidationService xmlValidationService;

  @Autowired
  NiemValidationService niemValidationService;

  /**
   * Validate one or more XML Schemas.
   *
   * @param file Single XML Schema or a zip file containing multiple XML Schemas.
   * @param mediaType File format for the validation results.
   */
  @PostMapping(value = "schemas/xml")
  public Object getXsdValidation(
      @Parameter(name = "file",
          description = "Single XML Schema or a zip file containing multiple XML Schemas.")
      @RequestPart(name = "file") MultipartFile file,
      @RequestParam(required = false, defaultValue = "json") ResultsFormat mediaType
  ) throws Exception {

    TestReport results = new TestReport();
    Test test = xmlValidationService.validateXsd(file);
    results.tests.add(test);
    return this.handleResults(results, mediaType, file);
  }

  /**
   * Validate one or more XML instances against XML schemas.
   *
   * @param xml An XML instance file or set of XML instance files in a zip file.
   * @param xsd An XML schema or set of XML schemas in a zip file.
   * @param mediaType File format for the validation results.
   */
  @PostMapping(value = "instances/xml")
  public Object getXmlValidation(
      @Parameter(name = "xml",
          description = "An XML instance file or set of XML instance files in a zip file.")
      @RequestPart(name = "xml") MultipartFile xml,
      @Parameter(name = "xsd", description = "An XML schema or set of XML schemas in a zip file.")
      @RequestPart(name = "xsd") MultipartFile xsd,
      @RequestParam(required = false, defaultValue = "json") ResultsFormat mediaType
  ) throws Exception {

    TestReport results = new TestReport();
    Test[] tests = this.xmlValidationService.validateXml(xml, xsd);
    results.tests.addAll(Arrays.asList(tests));
    return this.handleResults(results, mediaType, xml);
  }

  /**
   * Validate a XML catalog against the OASIS catalog schema.
   *
   * @param file An XML catalog file.
   * @param mediaType File format for the validation results.
   */
  @PostMapping(value = "xml-catalog")
  public Object getXmlCatalogXmlValidation(
      @Parameter(name = "file", description = "An XML catalog file.")
      @RequestPart(name = "file") MultipartFile file,
      @RequestParam(required = false, defaultValue = "json") ResultsFormat mediaType
  ) throws Exception {
    TestReport results = new TestReport();
    if ("zip".equals(gov.niem.tools.api.core.utils.FileUtils.getFileExtension(file))) {
      results.tests.addAll(this.xmlValidationService.validateXmlCatalogZip(file));
    }
    else {
      Test test = this.xmlValidationService.validateXmlCatalog(file);
      results.tests.add(test);
      results.tests.addAll(this.xmlValidationService.createUnavailableXmlCatalogChecks());
    }
    return this.handleResults(results, mediaType, file);
  }

  /**
   * Validate an IEPD / message catalog instance file against the NIEM IEPD /
   * message catalog schema.
   *
   * @param file An IEPD / message catalog instance file
   * @param mediaType File format for the validation results.
   */
  @PostMapping(value = "message-catalog")
  public Object getMessageCatalogXmlValidation(
      @Parameter(name = "file", description = "An IEPD or message catalog instance file.")
      @RequestPart(name = "file") MultipartFile file,
      @RequestParam(required = false, defaultValue = "json") ResultsFormat mediaType
  ) throws Exception {

    TestReport results = new TestReport();
    Test test = niemValidationService.validateMessageCatalog(file);
    results.tests.add(test);
    return this.handleResults(results, mediaType, file);
  }

  /**
   * Validate a CMF XML file against the NIEM CMF XML schema.
   *
   * @param file A CMF XML file.
   * @param mediaType File format for the validation results.
   */
  @PostMapping(value = "cmf/xml")
  public Object getCmfXmlValidation(
      @Parameter(name = "file", description = "A CMF XML file.")
      @RequestPart(name = "file") MultipartFile file,
      @RequestParam(required = false, defaultValue = "json") ResultsFormat mediaType
  ) throws Exception {

    TestReport results = new TestReport();
    Test test = niemValidationService.validateCmf(file);
    results.tests.add(test);
    return this.handleResults(results, mediaType, file);
  }

  /**
   * Validate a message specification or IEPD zip file against NIEM message
   * specification / IEPD conformance rules.
   *
   * <p>Runs the following checks:
   *
   * <ul>
   *   <li>Validates the MPD or IEPD catalog.</li>
   *   <li>Validates XML catalogs</li>
   *   <li>Validates XML schemas</li>
   *   <li>Validates XML schemas against NDR conformance rules</li>
   * </ul>
   *
   * @param file A message specification or IEPD zip file.
   * @param mediaType File format for the validation results.
   */
  @PostMapping(value = "message-specification")
  public Object getMessageSpecificationValidation(
      @Parameter(name = "file", description = "A message specification or IEPD zip file.")
      @RequestPart(name = "file") MultipartFile file,
      @RequestParam(required = false, defaultValue = "json") ResultsFormat mediaType
  ) throws Exception {

    TestReport results = new TestReport();
    List<Test> tests = niemValidationService.validateMessageSpecification(file);
    results.tests.addAll(tests);
    return this.handleResults(results, mediaType, file);
  }

  /**
   * Validate one or more XML Schemas against the NIEM Naming and Design Rules (NDR).
   *
   * @param file XML Schema or zip file
   * @param mediaType File format for the validation results.
   */
  @PostMapping(value = "schemas/ndr")
  @ApiResponse(responseCode = "400", description = "Bad Request", content = @Content)
  public Object getSchemaNdrValidation(
      @Parameter(name = "file", description = "An XML Schema or zip file.")
      @RequestPart(name = "file") MultipartFile file,
      @RequestParam(required = false, defaultValue = "json") ResultsFormat mediaType
  ) throws Exception {

    TestReport testReport = new TestReport();
    List<Test> tests = niemValidationService.validateXsdWithNdr(file);
    testReport.tests.addAll(tests);
    return this.handleResults(testReport, mediaType, file);
  }

  /**
   * Validate a JSON Schema.
   *
   * @param file A JSON Schema file
   */
  @Hidden
  @PostMapping(value = "schemas/json")
  public TestReport getSchemaJsonValidation(@RequestPart MultipartFile file) {
    // TODO: Validate JSON Schema
    return null;
  }

  /**
   * Validate a XML schema against NIEM qa rules and best practices.
   */
  @Hidden
  @PostMapping(value = "schemas/qa")
  public TestReport getSchemaQaValidation(@RequestPart MultipartFile file) {
    // TODO: Run QA on schemas
    return null;
  }

  /**
   * Validate one or more JSON instances against a JSON Schema.
   *
   * @param json A JSON instance file or set of JSON instance files in a zip file.
   * @param jsonSchema A JSON Schema file.
   */
  @Hidden
  @PostMapping(value = "instances/json")
  public TestReport getInstanceJsonValidation(
      @RequestPart MultipartFile json,
      @RequestPart MultipartFile jsonSchema) {
    // TODO: Validate JSON Instance
    return null;
  }

  /**
   * Validate a CMF XML file against NIEM CMF NDR rules.
   */
  @Hidden
  @PostMapping(value = "cmf/ndr")
  public TestReport getCmfNdrValidation(@RequestPart MultipartFile file) {
    // TODO: Validate a CMF file against model-related NDR rules.
    return null;
  }

  /**
   * Validate a CMF XML file against NIEM QA rules and best practices.
   */
  @Hidden
  @PostMapping(value = "cmf/qa")
  public TestReport getCmfQaValidation(@RequestPart MultipartFile file) {
    // TODO: Run QA against a CMF file.
    return null;
  }

  /**
   * Check a property for basic NDR conformance issues.
   *
   * @param property A NIEM property
   * @param niemVersionNumber Applicable base NIEM version number. Defaults to
   *     the current version if not provided.
   */
  @Hidden
  @PostMapping(value = "properties/qa")
  public TestReport getPropertyQaValidation(
      @RequestPart Property property,
      @PathVariable(required = false) String niemVersionNumber) {
    // TODO: Validate property
    return null;
  }

  /**
   * Check a property for basic NDR conformance issues.
   *
   * @param type A NIEM type
   * @param niemVersionNumber Applicable base NIEM version number. Defaults to
   *     the current version if not provided.
   */
  @Hidden
  @PostMapping(value = "types/qa")
  public TestReport getTypeQaValidation(
      @RequestPart Type type,
      @PathVariable(required = false) String niemVersionNumber) {
    // Validate type
    return null;
  }

  /**
   * Return validation results as JSON or a CSV.
   */
  private Object handleResults(TestReport testReport, ResultsFormat mediaType,
      MultipartFile file) throws Exception {

    ValidationController.normalizeResults(testReport);
    testReport.setDefaultComment();

    if (ResultsFormat.csv.equals(mediaType)) {
      return validationService.returnResultsAsCsv(testReport, file);
    }

    return testReport;
  }

  /**
   * Removes duplicate tests and results before any report representation is serialized.
   *
   * <p>Both JSON and CSV responses must describe the same normalized report. A linked set keeps
   * the existing stable test sorting while preserving the first occurrence of each result.
   *
   * @param testReport report to normalize in place
   */
  static void normalizeResults(TestReport testReport) {
    if (testReport.tests == null) {
      testReport.tests = new LinkedList<>();
      return;
    }

    Map<String, Test> testsById = new LinkedHashMap<>();
    List<Test> testsWithoutId = new LinkedList<>();
    for (Test test : testReport.tests) {
      if (test == null) {
        continue;
      }
      String testId = test.id;
      if (isBlank(testId)) {
        testsWithoutId.add(test);
        continue;
      }
      Test existingTest = testsById.get(testId);
      if (existingTest == null) {
        testsById.put(testId, test);
      }
      else {
        if (existingTest != test) {
          if (existingTest.results == null) {
            existingTest.results = new LinkedList<>();
          }
          if (test.results != null) {
            existingTest.results.addAll(test.results);
          }
          mergeTestMetadata(existingTest, test);
        }
      }
    }

    List<Test> testList = new LinkedList<>(testsById.values());
    testList.addAll(testsWithoutId);
    Collections.sort(testList,
        Comparator.comparing(Test::getId, Comparator.nullsFirst(String::compareTo)));
    testReport.tests = testList;

    for (Test test : testReport.tests) {
      if (test.results == null) {
        test.results = new LinkedList<>();
        continue;
      }
      Set<TestResult> testResultSet = new LinkedHashSet<>(test.results);
      testResultSet.remove(null);
      test.results = new LinkedList<>(testResultSet);
    }
  }

  /**
   * Retains the strongest execution outcome when tests with the same ID are merged.
   *
   * @param target test retained in the normalized report
   * @param source duplicate test whose metadata is being merged
   */
  private static void mergeTestMetadata(Test target, Test source) {
    if (target != source && source.ran) {
      target.runtime += source.runtime;
    }
    target.ran = target.ran || source.ran;
    if (evaluationStateRank(source.evaluationState) > evaluationStateRank(target.evaluationState)) {
      target.evaluationState = source.evaluationState;
      target.reasonCode = source.reasonCode;
    }
    else if (isBlank(target.reasonCode) && !isBlank(source.reasonCode)) {
      target.reasonCode = source.reasonCode;
    }
    boolean strongerStatus = statusRank(source.status) > statusRank(target.status);
    if (strongerStatus) {
      target.status = source.status;
    }
    boolean strongerSeverity = severityRank(source.severity) > severityRank(target.severity);
    if (strongerSeverity) {
      target.severity = source.severity;
    }
    if ((strongerStatus || strongerSeverity || isBlank(target.comments))
        && !isBlank(source.comments)) {
      target.comments = source.comments;
    }
    target.description = firstMeaningful(target.description, source.description);
    target.category = firstMeaningful(target.category, source.category);
    target.component = firstMeaningful(target.component, source.component);
    target.field = firstMeaningful(target.field, source.field);
    target.scope = firstMeaningful(target.scope, source.scope);
    target.source = firstMeaningful(target.source, source.source);
    target.specId = firstMeaningful(target.specId, source.specId);
    target.specUrl = firstMeaningful(target.specUrl, source.specUrl);
    target.ruleNumber = firstMeaningful(target.ruleNumber, source.ruleNumber);
    target.ruleUrl = firstMeaningful(target.ruleUrl, source.ruleUrl);
    target.exampleValid = firstMeaningful(target.exampleValid, source.exampleValid);
    target.exampleInvalid = firstMeaningful(target.exampleInvalid, source.exampleInvalid);
    target.exceptions = firstMeaningful(target.exceptions, source.exceptions);
    target.exceptionLabels = firstMeaningful(target.exceptionLabels, source.exceptionLabels);
    target.notes = firstMeaningful(target.notes, source.notes);
  }

  /**
   * Determines whether a report comment is absent or contains only whitespace.
   *
   * @param comments report summary comment
   * @return true when the comment has no meaningful content
   */
  private static boolean isBlank(String comments) {
    return comments == null || comments.isBlank();
  }

  /**
   * Retains an existing metadata value unless it is absent or blank.
   *
   * @param targetValue metadata value already retained
   * @param sourceValue metadata value from a duplicate test
   * @return the first meaningful value, or null when neither value is meaningful
   */
  private static String firstMeaningful(String targetValue, String sourceValue) {
    return isBlank(targetValue) && !isBlank(sourceValue) ? sourceValue : targetValue;
  }

  /**
   * Returns the report precedence of a result status.
   *
   * @param status result status
   * @return precedence value, with errors ranked highest
   */
  private static int statusRank(TestResult.Status status) {
    if (status == null) {
      return 0;
    }
    return switch (status) {
      case error -> 4;
      case warning -> 3;
      case info -> 2;
      case passed -> 1;
      case unset -> 0;
    };
  }

  /**
   * Returns the precedence used when duplicate tests carry different evaluation states.
   *
   * @param state evaluation state
   * @return precedence value, with completed evaluations ranked highest
   */
  private static int evaluationStateRank(Test.EvaluationState state) {
    if (state == null) {
      return 0;
    }
    return switch (state) {
      case evaluated -> 5;
      case execution_error -> 4;
      case blocked -> 3;
      case not_applicable -> 2;
      case insufficient_info -> 1;
    };
  }

  /**
   * Returns the report precedence of a test severity.
   *
   * @param severity test severity
   * @return precedence value, with errors ranked highest
   */
  private static int severityRank(Test.Severity severity) {
    if (severity == null) {
      return 0;
    }
    return switch (severity) {
      case error -> 3;
      case warning -> 2;
      case info -> 1;
    };
  }

}
