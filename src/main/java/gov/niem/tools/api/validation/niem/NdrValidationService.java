package gov.niem.tools.api.validation.niem;

import gov.niem.tools.api.core.utils.FileUtils;
import gov.niem.tools.api.validation.Test;
import gov.niem.tools.api.validation.Test.Severity;
import gov.niem.tools.api.validation.TestResult;
import gov.niem.tools.api.validation.TestResult.Status;
import gov.niem.tools.api.validation.ValidationUtils;

import com.fasterxml.jackson.core.exc.StreamReadException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DatabindException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.stream.StreamSource;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathExpressionException;
import lombok.extern.log4j.Log4j2;
import net.sf.saxon.s9api.Processor;
import net.sf.saxon.s9api.SaxonApiException;
import net.sf.saxon.s9api.Serializer;
import net.sf.saxon.s9api.Xslt30Transformer;
import net.sf.saxon.s9api.XsltCompiler;
import net.sf.saxon.s9api.XsltExecutable;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

/**
 * Validates XML Schemas against NDR validation rules.
 */
@Log4j2
@Service
public class NdrValidationService {

  private final Processor processor = new Processor(false);
  private final XsltCompiler compiler = this.processor.newXsltCompiler();

  private volatile Map<String, XsltExecutable> stylesheets = Collections.emptyMap();

  /**
   * Initializes NDR Schematron XSL rule files after application initialization.
   */
  @PostConstruct
  public void init() {
    try {
      this.initTransformers();
      log.info("NDR validators loaded");
    }
    catch (Exception exception) {
      log.error("NDR validators failed to load", exception);
      throw new IllegalStateException("NDR validators failed to load", exception);
    }
  }

  private String getNdrKey(String version, String target) {
    return String.format("%s-%s", version, target);
  }

  /**
   * Loads NDR Schematron XSL files.
   */
  private void initTransformers() throws IOException, SaxonApiException {
    if (this.stylesheets.isEmpty()) {
      Path tempPath = FileUtils.createTempDir("validation-ndr");
      try {
        ValidationUtils.copyClasspathFiles(tempPath, "validation/ndr");

        Map<String, XsltExecutable> loadedStylesheets = new HashMap<>();
        this.buildTransformer(tempPath, "3.0", "ref", loadedStylesheets);
        this.buildTransformer(tempPath, "3.0", "ext", loadedStylesheets);
        this.buildTransformer(tempPath, "4.0", "ref", loadedStylesheets);
        this.buildTransformer(tempPath, "4.0", "ext", loadedStylesheets);
        this.buildTransformer(tempPath, "5.0", "ref", loadedStylesheets);
        this.buildTransformer(tempPath, "5.0", "ext", loadedStylesheets);
        this.buildTransformer(tempPath, "6.0", "ref", loadedStylesheets);
        this.buildTransformer(tempPath, "6.0", "ext", loadedStylesheets);
        this.buildTransformer(tempPath, "6.0", "msg", loadedStylesheets);
        this.buildTransformer(tempPath, "6.0", "sub", loadedStylesheets);
        this.stylesheets = Map.copyOf(loadedStylesheets);
      }
      finally {
        FileUtils.deleteTempDirQuietly(tempPath);
      }
    }
  }

  /**
   * Compiles and loads NDR stylesheets to prepare for validation requests.
   */
  private void buildTransformer(Path tempPath, String version, String target,
      Map<String, XsltExecutable> loadedStylesheets)
      throws IOException, SaxonApiException {

    String ndrKey = this.getNdrKey(version, target);
    String filepathString = String.format("niem-ndr-rules-%s.xsl", ndrKey);
    File xslFile = FileUtils.file(tempPath + "/" + filepathString);

    XsltExecutable stylesheet = this.compiler.compile(xslFile);
    loadedStylesheets.put(ndrKey, stylesheet);
  }

  private String getXsdNdrKey(String conformanceTargets) {

    String regex;

    if (conformanceTargets == null) {
      return null;
    }
    else if (conformanceTargets.contains(
        "http://reference.niem.gov/niem/specification/naming-and-design-rules/")) {
      // NDR 3.0 - NDR 5.0
      regex = "http://reference.niem.gov/niem/specification/naming-and-design-rules/(.*)/#(.*)SchemaDocument";
    }
    else if (conformanceTargets.contains(
        "https://docs.oasis-open.org/niemopen/ns/specification/NDR/")) {
      // NDR 6.0
      regex = "https://docs.oasis-open.org/niemopen/ns/specification/NDR/(.*)/#(.*)SchemaDocument";
    }
    else {
      return null;
    }

    Pattern pattern = Pattern.compile(regex);
    Matcher matcher = pattern.matcher(conformanceTargets);

    if (!matcher.find()) {
      return null;
    }

    String version = matcher.group(1);
    String target = matcher.group(2);

    String majorVersion = version.contains(".")
        ? version.substring(0, version.indexOf('.')) : version;
    if (majorVersion.isBlank()) {
      return null;
    }

    int major;
    try {
      major = Integer.parseInt(majorVersion);
    }
    catch (NumberFormatException exception) {
      return null;
    }

    switch (target) {
      case "Reference":
        target = "ref";
        break;
      case "Extension":
        target = "ext";
        break;
      case "Message":
        target = major >= 6 ? "msg" : null;
        break;
      case "Subset":
        target = major >= 6 ? "sub" : null;
        break;
      default:
        return null;
    }

    return String.format("%s-%s", version, target);

  }

  private void skipTest(List<Test> tests, Test test, File file, Severity severity,
      Status status, String entityCategory, String message, String comment) {
    log.info(String.format("%s - %s", file.getName(), message));
    TestResult result = new TestResult(test.id);
    result.status = status;
    result.message = message;
    result.comment = comment == null ? "" : comment;
    result.location = file.getName();
    result.entityCategory = entityCategory;
    test.results.add(result);
    test.category = "validation";
    test.severity = severity;
    test.status = status;
    test.comments = message;
    test.endTest();
    test.ran = false;
    tests.add(test);
  }

  /**
   * Validate the given files against NDR rules.
   *
   * @param skipNiem - True to skip validation on files with target namespaces
   *     from the NIEM reference model.
   */
  public List<Test> validateXsdWithNdr(List<File> files, Boolean skipNiem) throws Exception {

    List<Test> tests = new LinkedList<>();

    if (skipNiem == null) {
      skipNiem = true;
    }

    XPath xpath = ValidationUtils.getXpath();

    List<File> xsdFiles = files.stream()
        .filter(file -> file.getName().toLowerCase(Locale.ROOT).endsWith(".xsd")).toList();

    for (File file : xsdFiles) {
      Test test = new Test("validate-ndr",
          "Validate NIEM XML schemas against NDR conformance rules");
      test.startTest();
      test.results = new LinkedList<>();

      Document document;
      try {
        document = ValidationUtils.getDocument(file);
      }
      catch (ParserConfigurationException | SAXException | IOException exception) {
        this.failTest(tests, test, file, exception);
        continue;
      }

      String targetNamespace = ValidationUtils.getXsdRootAttributeValue(document,
          xpath, "targetNamespace");

      if (file.getName().endsWith("structures.xsd")
          || file.getName().endsWith("code-lists-instance.xsd")
          || file.getName().endsWith("code-lists-schema-appinfo.xsd")
          || file.getName().endsWith("conformanceTargets.xsd")
          || file.getName().endsWith("appinfo.xsd")) {
        String message = "Skipped validation on NIEM utility schema.";
        this.skipTest(tests, test, file, Severity.info, Status.info, "utility", message, null);
        continue;
      }

      if (targetNamespace == null) {
        String message = "No target namespace found.  This attribute is required for NIEM conformant schemas.";
        String comment = "This warning can be ignored for external standards that are properly handled via NIEM adapter types";
        this.skipTest(tests, test, file, Severity.warning, Status.warning, null, message, comment);
        continue;
      }

      if (skipNiem == true && targetNamespace.startsWith("http://release.niem.gov/niem/")) {
        String message = "Skipped validation on schema with a reserved NIEM uri ('http://release.niem.gov/niem/').";
        this.skipTest(tests, test, file, Severity.info, Status.info, null, message, null);
        continue;
      }

      String conformanceTargets = ValidationUtils.getXsdRootAttributeValue(document,
          xpath, "conformanceTargets");

      String ndrKey = this.getXsdNdrKey(conformanceTargets);

      if (ndrKey == null) {
        String message = "NO NDR CONFORMANCE TARGET FOUND.  UNABLE TO RUN VALIDATION TESTS.";
        String comment = "Unless this is an external standard, NIEM schemas should contain a conformance target which indicates which NDR rule set to use for conformance validation.  See https://niem.github.io/reference/concepts/namespace/#conformance-targets-1 for more.";
        this.skipTest(tests, test, file, Severity.warning, Status.warning,
            "no ndr", message, comment);
        continue;
      }
      XsltExecutable stylesheet = this.stylesheets.get(ndrKey);
      if (stylesheet == null) {
        String message = "NO MATCHING RULE SET FOUND.  UNABLE TO RUN VALIDATION TESTS.";
        this.skipTest(tests, test, file, Severity.warning, Status.warning, null, message, "");
        continue;
      }

      File tempResultsFiles = FileUtils.createTempFile("validation-ndr", "xml");
      try {
        Xslt30Transformer transformer = stylesheet.load30();
        // Serializer out = this.processor.newSerializer(new File(file.getName() + "-results.xml"));
        Serializer out = this.processor.newSerializer(tempResultsFiles);
        out.setOutputProperty(Serializer.Property.METHOD, "xml");
        out.setOutputProperty(Serializer.Property.INDENT, "yes");
        transformer.transform(new StreamSource(file), out);

        List<Test> ndrResults = this.processResults(tempResultsFiles,
            file.getName(), ndrKey, document, xpath);
        tests.addAll(ndrResults);
      }
      catch (Exception exception) {
        this.failTest(tests, test, file,
            "Unable to run NDR validation for schema.", exception);
      }
      finally {
        FileUtils.deleteTempFileQuietly(tempResultsFiles.toPath());
      }
    }

    return tests;

  }

  /**
   * Records a schema parsing failure without aborting NDR validation for the remaining files.
   *
   * @param tests validation tests being accumulated
   * @param test test associated with the schema
   * @param file schema that could not be parsed
   * @param exception parsing failure to expose as a diagnostic
   */
  private void failTest(List<Test> tests, Test test, File file, Exception exception) {
    this.failTest(tests, test, file, "Unable to parse XML schema for NDR validation.", exception);
  }

  /**
   * Records an NDR processing failure without aborting validation for the remaining files.
   *
   * @param tests validation tests being accumulated
   * @param test test associated with the schema
   * @param file schema that could not be processed
   * @param message bounded client-facing failure message
   * @param exception processing failure to expose as a diagnostic
   */
  private void failTest(List<Test> tests, Test test, File file, String message,
      Exception exception) {
    TestResult result = new TestResult(test.id);
    result.status = Status.error;
    result.message = message;
    result.comment = exception.getLocalizedMessage() == null
        ? "" : exception.getLocalizedMessage();
    result.location = file.getName();
    test.category = "validation";
    test.severity = Severity.error;
    test.status = Status.error;
    test.comments = message;
    test.results.add(result);
    test.endTest();
    tests.add(test);
  }

  private Map<String, String[]> loadRuleNumberMap()
      throws StreamReadException, DatabindException, IOException {
    ObjectMapper objectMapper = new ObjectMapper();
    String resourcePath = "/validation/ndr/ndr-5.0-to-6.0-ruleNumbers.json";
    try (InputStream inputStream = getClass().getResourceAsStream(resourcePath)) {
      if (inputStream == null) {
        throw new IOException("Missing NDR rule-number mapping resource: " + resourcePath);
      }
      return objectMapper.readValue(inputStream, new TypeReference<Map<String, String[]>>() {});
    }
  }

  /**
   * Convert results in a SVRL format into a validation report.
   *
   * @todo Remove NDR 5.0 to 6.0 rule number mapping code once changes to support new
   *     NDR 6.0 rules are implemented and the 6.0 XSL files provide the real numbers.
   */
  private List<Test> processResults(File file, String filename, String ndrKey,
      Document document, XPath xpath) throws IOException, XPathExpressionException {

    List<Test> tests = new LinkedList<>();

    Map<String, String[]> ruleNumberMap = null;
    if (ndrKey.startsWith("6.0")) {
      ruleNumberMap = this.loadRuleNumberMap();
    }

    try (BufferedReader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
      String line = reader.readLine();

      while (line != null) {
        if (!this.isSvrlElement(line, "active-pattern")) {
          line = reader.readLine();
          continue;
        }

        // Rule ID
        line = this.readRequiredLine(reader, "rule identifier");

        if (line.contains("line=")) {
          line = this.readRequiredLine(reader, "rule identifier");
        }

        String ruleId = this.getRequiredAttribute(line, "id", "rule identifier");

        // Rule title
        line = this.readRequiredLine(reader, "rule title");
        final String ruleTitle = this.getRequiredAttribute(line, "name", "rule title");

        // Handle 6.0 rule number mapping (first entry)
        String[] updatedRuleNumbers = null;
        if (ruleNumberMap != null) {
          updatedRuleNumbers = ruleNumberMap.get(ruleId);
          if (updatedRuleNumbers != null && updatedRuleNumbers.length > 0) {
            // Replace parsed rule number with first entry from the mapping
            ruleId = updatedRuleNumbers[0];
          }
        }

        Test test = new Test("validate-ndr-" + ruleId);
        test.startTest();

        // Fix inconsistent rule number formatting
        test.id = test.id.replace("rule1", "rule_1");
        test.id = test.id.replace("rule7", "rule_7");
        test.id = test.id.replace("rule8", "rule_8");
        test.id = test.id.replace("rule9", "rule_9");

        // Add leading zero to fix rule sort
        String ruleNumber = ruleId.replace("rule", "").replace("_", "");
        int majorDigit = Integer.parseInt(ruleNumber.split("-")[0]);
        int minorDigit = Integer.parseInt(ruleNumber.split("-")[1]);

        // Pad major and minor digit with a leading zero if needed for sorting
        test.id = "validate-ndr-rule_"
            + String.format("%02d", majorDigit) + "-"
            + String.format("%02d", minorDigit);

        test.ruleNumber = ruleId;
        String ruleUrlKey = ndrKey;
        if (ndrKey.startsWith("6.0")
            && (updatedRuleNumbers == null || updatedRuleNumbers.length == 0)) {
          ruleUrlKey = "5.0-" + ndrKey.substring(ndrKey.indexOf('-') + 1);
        }
        test.ruleUrl = this.getRuleUrl(ruleUrlKey, ruleId);
        test.results = new LinkedList<>();
        test.ran = true;
        test.description = ruleTitle;
        test.notes = String.format("Validated %s with NDR %s rules", filename, ndrKey);

        // Results
        line = reader.readLine();

        while (line != null && !this.isSvrlElement(line, "active-pattern")) {

          TestResult result = new TestResult(test.id);
          result.location = filename;
          result.entity = "";
          result.entityCategory = "";
          result.comment = "";

          String expression = "";

          if (this.isSvrlElement(line, "failed-assert")) {
            // Report error
            result.status = Status.error;
            test.severity = Severity.error;

            line = this.readRequiredLine(reader, "failed assertion location");
            expression = line;

            line = this.readRequiredLine(reader, "failed assertion message");
            String message = line;

            result.message = this.extractSvrlText(message);
            result.comment = "";
            test.results.add(result);
            this.getLocation(result, expression, document, xpath);
          }
          else if (this.isSvrlElement(line, "successful-report")) {
            // Report warning
            line = this.readRequiredLine(reader, "successful report role");
            // String role = line;

            // Get xpath to component
            line = this.readRequiredLine(reader, "successful report location");
            expression = line;

            // Get rule description
            final String comment = this.readRequiredLine(reader, "successful report message");

            result.status = Status.warning;
            test.severity = Severity.warning;
            result.message = "";
            result.comment = this.extractSvrlText(comment);
            test.results.add(result);
            this.getLocation(result, expression, document, xpath);
          }

          // Temporary special processing for 6.0 rules.  Structural SVRL nodes such as
          // fired-rule do not create findings and must not receive mapped-rule comments.
          if (result.status != Status.unset && ndrKey.startsWith("6.0")) {
            if (updatedRuleNumbers != null && updatedRuleNumbers.length > 1) {
              // Note the additional 6.0 rule numbers when one 5.0 rule maps to multiple 6.0 rules
              String[] remainingRuleNumbers = Arrays.copyOfRange(updatedRuleNumbers,
                  1, updatedRuleNumbers.length);
              result.comment += String.format(" Also see NDR 6.0 rule(s) %s",
                  String.join(", ", remainingRuleNumbers));
            }
          }

          line = reader.readLine();
        }

        if (ndrKey.startsWith("6.0")
            && (updatedRuleNumbers == null || updatedRuleNumbers.length == 0)) {
          // 5.0 rule number did not map to 6.0 rule set. Keep ruleNumber stable for clients.
          test.notes += " NDR 5.0-only rule.";
        }

        if (test.results.isEmpty()) {
          NdrValidationService.addPassedResult(test, filename);
        }
        else {
          NdrValidationService.updateTestMetadata(test);
        }

        test.endTest();

        // if (test.countErrors() > 0 || test.countWarnings() > 0) {
        tests.add(test);
        // }
      }
    }

    if (ndrKey.startsWith("6.0")) {
      tests = processNdr6Results(tests);
    }

    Collections.sort(tests, Comparator.comparing(Test::getId));

    return tests;
  }

  /**
   * Reads one required line from a generated SVRL document.
   *
   * @param reader SVRL reader
   * @param description expected content description
   * @return next line
   * @throws IOException when the generated result is truncated
   */
  private String readRequiredLine(BufferedReader reader, String description) throws IOException {
    String line = reader.readLine();
    if (line == null) {
      throw new IOException("Malformed SVRL output: missing " + description);
    }
    return line;
  }

  /**
   * Checks whether a serialized SVRL line starts with the requested opening element.
   *
   * @param line serialized SVRL line
   * @param element local SVRL element name
   * @return true when the line contains the requested opening element
   */
  private boolean isSvrlElement(String line, String element) {
    if (line == null) {
      return false;
    }
    String prefix = "<svrl:" + element;
    String trimmed = line.trim();
    if (!trimmed.startsWith(prefix)) {
      return false;
    }
    if (trimmed.length() == prefix.length()) {
      return true;
    }
    char nextCharacter = trimmed.charAt(prefix.length());
    return Character.isWhitespace(nextCharacter) || nextCharacter == '>'
        || nextCharacter == '/';
  }

  /**
   * Extracts a required attribute from one generated SVRL line.
   *
   * @param line SVRL line containing the attribute
   * @param attribute attribute name
   * @param description expected content description
   * @return attribute value
   * @throws IOException when the attribute is absent
   */
  private String getRequiredAttribute(String line, String attribute, String description)
      throws IOException {
    Pattern pattern = Pattern.compile("\\b" + Pattern.quote(attribute) + "=\"([^\"]*)\"");
    Matcher matcher = pattern.matcher(line);
    if (!matcher.find()) {
      throw new IOException("Malformed SVRL output: missing " + description);
    }
    return matcher.group(1);
  }

  /**
   * Adds the standard successful result for an NDR rule with no findings.
   *
   * @param test rule test that completed without findings
   * @param filename schema filename used as the result location
   */
  static void addPassedResult(Test test, String filename) {
    if (test.results == null) {
      test.results = new LinkedList<>();
    }
    TestResult result = new TestResult(test.id);
    result.status = Status.passed;
    result.location = filename;
    result.entity = "";
    result.entityCategory = "";
    result.message = "";
    result.comment = "";
    test.results.add(result);
    test.status = Status.passed;
    test.severity = Severity.info;
    test.comments = "Validation succeeded";
    test.ran = true;
  }

  /**
   * TODO: Still using NDR 5.0 Schematron rules with updated NDR 6.0 rule numbers.
   * Some rules map 1 or many to many.  Need to combined results for those cases
   * where multiple rules map to one NDR 6.0 rule.
   */
  private List<Test> processNdr6Results(List<Test> tests) {

    if (tests == null || tests.isEmpty()) {
      return new LinkedList<>();
    }

    List<Test> validTests = tests.stream()
        .filter(test -> test != null && test.id != null && !test.id.isBlank())
        .toList();
    List<String> testIdList = validTests.stream().map(Test::getId).toList();
    Set<String> testIdSet = new LinkedHashSet<>(testIdList);
    List<Test> mergedTests = new LinkedList<>();

    for (String testId : testIdSet) {

      List<Test> filteredTests = validTests.stream()
          .filter(test -> test.id.equals(testId))
          .toList();

      Optional<Test> ranTest = filteredTests.stream()
          .filter(test -> test.ran)
          .findFirst();
      Test resultTest = ranTest.orElse(filteredTests.get(0));

      List<TestResult> testResults = new LinkedList<>();
      float runtime = 0F;
      Set<Test> seenTests = Collections.newSetFromMap(new IdentityHashMap<>());
      for (Test currentTest : filteredTests) {
        if (!seenTests.add(currentTest)) {
          continue;
        }
        this.mergeMissingRuleMetadata(resultTest, currentTest);
        if (currentTest.results != null) {
          testResults.addAll(currentTest.results);
        }
        if (currentTest.ran) {
          runtime += currentTest.runtime;
        }
      }
      resultTest.results = testResults;
      resultTest.runtime = runtime;
      resultTest.ran = ranTest.isPresent();
      NdrValidationService.updateTestMetadata(resultTest);
      mergedTests.add(resultTest);

    }

    return mergedTests;

  }

  /**
   * Retains rule metadata when an executed test is anchored by a sparse duplicate.
   *
   * @param target test retained as the merged result anchor
   * @param source duplicate test supplying optional metadata
   */
  private void mergeMissingRuleMetadata(Test target, Test source) {
    target.description = this.firstMeaningful(target.description, source.description);
    target.category = this.firstMeaningful(target.category, source.category);
    target.component = this.firstMeaningful(target.component, source.component);
    target.field = this.firstMeaningful(target.field, source.field);
    target.scope = this.firstMeaningful(target.scope, source.scope);
    target.source = this.firstMeaningful(target.source, source.source);
    target.specId = this.firstMeaningful(target.specId, source.specId);
    target.specUrl = this.firstMeaningful(target.specUrl, source.specUrl);
    target.ruleNumber = this.firstMeaningful(target.ruleNumber, source.ruleNumber);
    target.ruleUrl = this.firstMeaningful(target.ruleUrl, source.ruleUrl);
    target.exampleValid = this.firstMeaningful(target.exampleValid, source.exampleValid);
    target.exampleInvalid = this.firstMeaningful(target.exampleInvalid, source.exampleInvalid);
    target.exceptions = this.firstMeaningful(target.exceptions, source.exceptions);
    target.exceptionLabels = this.firstMeaningful(target.exceptionLabels, source.exceptionLabels);
    target.notes = this.firstMeaningful(target.notes, source.notes);
  }

  /**
   * Returns the first nonblank rule metadata value.
   *
   * @param targetValue value already retained by the merged test
   * @param sourceValue value supplied by a duplicate test
   * @return existing value unless it is blank and the source is meaningful
   */
  private String firstMeaningful(String targetValue, String sourceValue) {
    if (targetValue == null || targetValue.isBlank()) {
      return sourceValue == null || sourceValue.isBlank() ? targetValue : sourceValue;
    }
    return targetValue;
  }

  /**
   * Synchronizes rule-test status and severity with the strongest result it contains.
   *
   * @param test NDR rule test whose result metadata has been populated
   */
  static void updateTestMetadata(Test test) {
    Status strongestStatus = Status.unset;
    if (test.results != null) {
      for (TestResult result : test.results) {
        if (result != null && statusRank(result.status) > statusRank(strongestStatus)) {
          strongestStatus = result.status;
        }
      }
    }

    test.status = strongestStatus;
    test.severity = switch (strongestStatus) {
      case error -> Severity.error;
      case warning -> Severity.warning;
      default -> Severity.info;
    };
    test.comments = switch (strongestStatus) {
      case error -> "Validation failed";
      case warning -> "Validation encountered warnings";
      case passed -> "Validation succeeded";
      default -> "";
    };
  }

  /**
   * Returns the precedence of a result status when rule findings are combined.
   *
   * @param status result status
   * @return precedence value, with errors ranked highest
   */
  private static int statusRank(Status status) {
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

  private String getRuleUrl(String ndrKey, String ruleId) {
    String version = ndrKey.substring(0, 3);
    switch (version) {
      case "3.0":
        return "https://reference.niem.gov/niem/specification/naming-and-design-rules/3.0/niem-ndr-3.0.html#" + ruleId;
      case "4.0":
        return "https://reference.niem.gov/niem/specification/naming-and-design-rules/4.0/niem-ndr-4.0.html#" + ruleId;
      case "5.0":
        return "https://reference.niem.gov/niem/specification/naming-and-design-rules/5.0/niem-ndr-5.0.html#" + ruleId;
      case "6.0":
        return "https://niemopen.github.io/niem-naming-design-rules/ndr-v6.0-psd01.html#" + ruleId;
      default:
        return "";
    }
  }

  /**
   * Removes an SVRL text wrapper while preserving the finding text itself.
   *
   * @param line serialized SVRL text element
   * @return text content without formatter whitespace or SVRL markup
   */
  private String extractSvrlText(String line) {
    String text = line.replaceFirst("^\\s*<svrl:text(?:\\s[^>]*)?>", "");
    return text.replaceFirst("</svrl:text>\\s*$", "");
  }

  private void getLocation(TestResult result, String location, Document document, XPath xpath)
      throws XPathExpressionException {

    String expression = location
        .replaceFirst("^ *location=\"", "")
        .replace("\">", "");

    // TODO: Fix URI awareness
    expression = expression
        // NDR-5.0-Schematron-style expression fix
        .replaceAll(" and namespace-uri\\(\\)='http:\\/\\/www.w3.org\\/2001\\/XMLSchema'", "")

        // NDR-6.0-Schematron-style expression fix
        .replaceAll("\\[namespace-uri\\(\\)='http:\\/\\/www.w3.org\\/2001\\/XMLSchema", "")
        .replaceAll("\\*:", "*[local-name()='");

    log.debug("Input file: " + result.location);
    log.debug("Schematron location: " + location.trim());
    log.debug("Modified xpath expression: " + expression);

    Node node = null;

    try {
      node = ValidationUtils.getXpathResult(document, xpath, expression);
    }
    catch (Exception exception) {
      log.error(exception.getMessage());
    }

    if (node != null) {
      result.entityCategory = node.getNodeName();
      log.info(result.entityCategory);

      if (result.entityCategory.equals("xs:documentation")) {
        Node parent = node.getParentNode();
        Node component = parent == null ? null : parent.getParentNode();
        if (component != null) {
          node = component;
          result.entityCategory = node.getNodeName();
        }
      }

      String nodeLabel = this.getNodeLabel(node);
      result.entity = nodeLabel == null ? "" : nodeLabel;

      log.info(result.entityCategory + " - " + result.entity);

    }
  }

  /**
   * Gets the value of the attribute with the given attribute name from the given node,
   * or walks up the node parent hierarchy until it reaches such a node.  Returns
   * null if not found.
   */
  private String getNodeLabel(Node node) {

    if (node == null) {
      return null;
    }

    NamedNodeMap nodeMap = node.getAttributes();

    if (nodeMap == null) {
      return null;
    }

    // Look for attribute "name"
    Node attributeNode = nodeMap.getNamedItem("name");

    if (attributeNode == null) {
      // Look for attribute "value", e.g., `<xs:enumeration value="ABC">
      attributeNode = nodeMap.getNamedItem("value");
    }

    if (attributeNode == null) {
      // Recurse on parent node
      return this.getNodeLabel(node.getParentNode());
    }

    return attributeNode.getNodeValue();

  }

}
