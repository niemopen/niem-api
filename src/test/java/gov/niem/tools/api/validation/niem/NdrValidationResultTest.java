
package gov.niem.tools.api.validation.niem;

import gov.niem.tools.api.validation.Test;
import gov.niem.tools.api.validation.TestResult;
import gov.niem.tools.api.validation.ValidationUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedList;
import java.util.List;
import javax.xml.xpath.XPath;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Document;

/**
 * Verifies NDR rule result finalization.
 */
public class NdrValidationResultTest {

  @TempDir
  Path tempDir;

  /**
   * Records a passed result when an executed rule has no findings.
   */
  @org.junit.jupiter.api.Test
  public void addsPassedResultForRuleWithoutFindings() {
    Test ruleTest = new Test("validate-ndr-rule_04-04");

    NdrValidationService.addPassedResult(ruleTest, "schema.xsd");

    assertEquals(TestResult.Status.passed, ruleTest.status);
    assertEquals(Test.Severity.info, ruleTest.severity);
    assertEquals("Validation succeeded", ruleTest.comments);
    assertTrue(ruleTest.ran);
    assertEquals(1, ruleTest.results.size());
    assertEquals(TestResult.Status.passed, ruleTest.results.get(0).status);
    assertEquals("schema.xsd", ruleTest.results.get(0).location);
  }

  /**
   * Promotes finding status and severity to the enclosing NDR rule test.
   */
  @org.junit.jupiter.api.Test
  public void updatesRuleMetadataFromStrongestFinding() {
    Test ruleTest = new Test("validate-ndr-rule_04-04");
    ruleTest.results = new LinkedList<>();

    TestResult warning = new TestResult(ruleTest.id);
    warning.status = TestResult.Status.warning;
    TestResult error = new TestResult(ruleTest.id);
    error.status = TestResult.Status.error;
    ruleTest.results.add(warning);
    ruleTest.results.add(error);

    NdrValidationService.updateTestMetadata(ruleTest);

    assertEquals(TestResult.Status.error, ruleTest.status);
    assertEquals(Test.Severity.error, ruleTest.severity);
    assertEquals("Validation failed", ruleTest.comments);
  }

  /**
   * Leaves a rule test well-formed when no result collection is available.
   */
  @org.junit.jupiter.api.Test
  public void handlesMissingRuleResults() {
    Test ruleTest = new Test("validate-ndr-rule_04-04");
    ruleTest.results = null;

    NdrValidationService.updateTestMetadata(ruleTest);

    assertEquals(TestResult.Status.unset, ruleTest.status);
    assertEquals(Test.Severity.info, ruleTest.severity);
    assertEquals("", ruleTest.comments);
  }

  /**
   * Keeps skipped schemas' enclosing test metadata consistent with their diagnostic result.
   */
  @org.junit.jupiter.api.Test
  public void reportsSkippedSchemaMetadata() throws Exception {
    Path schema = tempDir.resolve("schema.xsd");
    Files.writeString(schema, "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
        + " targetNamespace=\"urn:test\"/>");

    List<Test> tests = new NdrValidationService()
        .validateXsdWithNdr(List.of(schema.toFile()), true);

    assertEquals(1, tests.size());
    Test skippedTest = tests.get(0);
    assertEquals(TestResult.Status.warning, skippedTest.status);
    assertEquals(Test.Severity.warning, skippedTest.severity);
    assertEquals("NO NDR CONFORMANCE TARGET FOUND.  UNABLE TO RUN VALIDATION TESTS.",
        skippedTest.comments);
    assertFalse(skippedTest.ran);
    assertEquals(TestResult.Status.warning, skippedTest.results.get(0).status);
    assertEquals("schema.xsd", skippedTest.results.get(0).location);
  }

  /**
   * Ignores structural SVRL nodes while retaining complete NDR findings.
   */
  @org.junit.jupiter.api.Test
  public void ignoresStructuralSvrlNodes() throws Exception {
    Path schema = tempDir.resolve("schema.xsd");
    Files.writeString(schema, "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
        + " targetNamespace=\"urn:test\"><xs:element name=\"Root\""
        + " type=\"xs:string\"/></xs:schema>");
    Path svrl = tempDir.resolve("results.xml");
    Files.writeString(svrl, String.join("\n",
         "\t<svrl:active-pattern ",
        "   id=\"rule_4-1\"",
         "   name=\"Test rule\"",
         "<svrl:fired-rule context=\"xs:schema\"/>",
          "<svrl:failed-assertion/>",
          "\t<svrl:failed-assert>",
         "      location=\"/xs:schema\">",
         "        <svrl:text xmlns:svrl=\"http://purl.oclc.org/dsdl/svrl\">Test finding</svrl:text>  ",
         "</svrl:failed-assert>",
          "<svrl:successful-report>",
         "      role=\"warning\"",
         "      location=\"/xs:schema\">",
         "      <svrl:text>Test warning</svrl:text>",
         "</svrl:successful-report>",
         "</svrl:schematron-output>"));

    NdrValidationService service = new NdrValidationService();
    Method processResults = NdrValidationService.class.getDeclaredMethod("processResults",
        File.class, String.class, String.class, Document.class, XPath.class);
    processResults.setAccessible(true);
    @SuppressWarnings("unchecked")
    List<Test> tests = (List<Test>) processResults.invoke(service, svrl.toFile(), "schema.xsd",
        "5.0-ref", ValidationUtils.getDocument(schema.toFile()), ValidationUtils.getXpath());

    assertEquals(1, tests.size());
    assertTrue(tests.get(0).ran);
    assertTrue(tests.get(0).runtime >= 0F);
    assertEquals(2, tests.get(0).results.size());
    assertEquals("Test finding", tests.get(0).results.get(0).message);
    assertEquals("", tests.get(0).results.get(1).message);
    assertEquals("", tests.get(0).results.get(0).entity);
    assertTrue(tests.stream().flatMap(test -> test.results.stream())
        .allMatch(result -> result.status != TestResult.Status.unset));
    assertTrue(tests.stream().flatMap(test -> test.results.stream())
        .allMatch(result -> result.comment != null));
  }

  /**
   * Keeps a finding when a documentation XPath has no component ancestor.
   */
  @org.junit.jupiter.api.Test
  public void handlesDocumentationWithoutComponentAncestor() throws Exception {
    Path schema = tempDir.resolve("documentation.xsd");
    Files.writeString(schema, "<xs:documentation xmlns:xs=\"http://www.w3.org/2001/XMLSchema\"/>");
    Path svrl = tempDir.resolve("documentation-results.xml");
    Files.writeString(svrl, String.join("\n",
        "   <svrl:active-pattern ",
        "   id=\"rule_4-1\"",
        "   name=\"Documentation rule\"",
        "   <svrl:failed-assert>",
        "      location=\"/xs:documentation\">",
        "      <svrl:text>Test finding</svrl:text>",
        "</svrl:failed-assert>",
        "</svrl:schematron-output>"));

    List<Test> tests = this.processResults(svrl, schema, "5.0-ref");

    assertEquals(1, tests.size());
    assertEquals("xs:documentation", tests.get(0).results.get(0).entityCategory);
    assertEquals("", tests.get(0).results.get(0).entity);
  }

  /**
   * Reports an explicit empty NDR 6.0 mapping as a legacy-only rule.
   */
  @org.junit.jupiter.api.Test
  public void reportsEmptyNdrSixMapping() throws Exception {
    Path schema = tempDir.resolve("schema.xsd");
    Files.writeString(schema, "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
        + " targetNamespace=\"urn:test\"/>");
    Path svrl = tempDir.resolve("empty-mapping-results.xml");
    Files.writeString(svrl, String.join("\n",
        "   <svrl:active-pattern ",
        "   id=\"rule_5-1\"",
        "   name=\"Legacy rule\"",
        "   <svrl:failed-assert>",
        "      location=\"/xs:schema\">",
        "      <svrl:text>Test finding</svrl:text>",
        "</svrl:failed-assert>",
        "</svrl:schematron-output>"));

    List<Test> tests = this.processResults(svrl, schema, "6.0-ref");

    assertEquals(1, tests.size());
    assertEquals("rule_5-1", tests.get(0).ruleNumber);
    assertTrue(tests.get(0).ruleUrl.contains("naming-and-design-rules/5.0/"));
    assertTrue(tests.get(0).notes.endsWith("NDR 5.0-only rule."));
    assertEquals(TestResult.Status.error, tests.get(0).status);
  }

  /**
   * Merges findings from legacy rules that map to one NDR 6.0 rule in input order.
   */
  @org.junit.jupiter.api.Test
  public void mergesMappedRuleFindingsDeterministically() throws Exception {
    Test first = this.ruleTest("validate-ndr-rule_09-15", "first description", "first");
    Test second = this.ruleTest("validate-ndr-rule_09-15", "second description", "second");
    first.runtime = 1.25F;
    second.runtime = 0.75F;

    Method mergeResults = NdrValidationService.class.getDeclaredMethod("processNdr6Results",
        List.class);
    mergeResults.setAccessible(true);
    @SuppressWarnings("unchecked")
    List<Test> merged = (List<Test>) mergeResults.invoke(new NdrValidationService(),
        List.of(first, second));

    assertEquals(1, merged.size());
    assertEquals("first description", merged.get(0).description);
    assertEquals(2F, merged.get(0).runtime, 0.0001F);
    assertEquals(List.of("first", "second"), merged.get(0).results.stream()
        .map(result -> result.message).toList());
  }

  /**
   * Avoids duplicating NDR findings when the same test object is referenced repeatedly.
   */
  @org.junit.jupiter.api.Test
  public void doesNotDoubleCountRepeatedNdrTestReferences() throws Exception {
    Test test = this.ruleTest("validate-ndr-rule_09-15", "rule description", "finding");
    test.runtime = 1.5F;

    Method mergeResults = NdrValidationService.class.getDeclaredMethod("processNdr6Results",
        List.class);
    mergeResults.setAccessible(true);
    @SuppressWarnings("unchecked")
    List<Test> merged = (List<Test>) mergeResults.invoke(new NdrValidationService(),
        List.of(test, test));

    assertEquals(1, merged.size());
    assertEquals(1, merged.get(0).results.size());
    assertEquals(1.5F, merged.get(0).runtime, 0.0001F);
  }

  /**
   * Ignores malformed NDR merge inputs without aborting valid rule aggregation.
   */
  @org.junit.jupiter.api.Test
  public void ignoresMalformedNdrMergeInputs() throws Exception {
    Test validTest = this.ruleTest("validate-ndr-rule_09-15", "rule description", "finding");
    List<Test> inputs = new LinkedList<>();
    inputs.add(null);
    inputs.add(new Test(""));
    inputs.add(new Test("   "));
    inputs.add(validTest);

    Method mergeResults = NdrValidationService.class.getDeclaredMethod("processNdr6Results",
        List.class);
    mergeResults.setAccessible(true);
    @SuppressWarnings("unchecked")
    List<Test> merged = (List<Test>) mergeResults.invoke(new NdrValidationService(), inputs);

    assertEquals(1, merged.size());
    assertEquals(validTest.id, merged.get(0).id);
    assertTrue(merged.get(0).ran);
  }

  /**
   * Treats an absent NDR merge input list as an empty result.
   */
  @org.junit.jupiter.api.Test
  public void handlesMissingNdrMergeInputs() throws Exception {
    Method mergeResults = NdrValidationService.class.getDeclaredMethod("processNdr6Results",
        List.class);
    mergeResults.setAccessible(true);

    @SuppressWarnings("unchecked")
    List<Test> merged = (List<Test>) mergeResults.invoke(new NdrValidationService(),
        new Object[] {null});

    assertTrue(merged.isEmpty());
  }

  /**
   * Preserves skipped NDR rule tests when no grouped test was executed.
   */
  @org.junit.jupiter.api.Test
  public void preservesSkippedNdrTestsDuringMerge() throws Exception {
    Test skippedTest = new Test("validate-ndr-rule_09-15", "Skipped rule");
    skippedTest.ran = false;
    skippedTest.results = new LinkedList<>();
    TestResult result = new TestResult(skippedTest.id);
    result.status = TestResult.Status.warning;
    result.message = "Rule was skipped";
    skippedTest.results.add(result);

    Method mergeResults = NdrValidationService.class.getDeclaredMethod("processNdr6Results",
        List.class);
    mergeResults.setAccessible(true);
    @SuppressWarnings("unchecked")
    List<Test> merged = (List<Test>) mergeResults.invoke(new NdrValidationService(),
        List.of(skippedTest));

    assertEquals(1, merged.size());
    assertFalse(merged.get(0).ran);
    assertEquals(TestResult.Status.warning, merged.get(0).status);
    assertEquals(Test.Severity.warning, merged.get(0).severity);
    assertEquals("Validation encountered warnings", merged.get(0).comments);
  }

  /**
   * Preserves rule metadata from a skipped duplicate when an executed test is the anchor.
   */
  @org.junit.jupiter.api.Test
  public void preservesMetadataAcrossSkippedAndExecutedRules() throws Exception {
    Test skippedTest = new Test("validate-ndr-rule_09-15");
    skippedTest.description = "Canonical rule description";
    skippedTest.ruleNumber = "rule_09-15";
    skippedTest.ruleUrl = "https://example.test/rule";
    skippedTest.notes = "Rule metadata";
    skippedTest.results = new LinkedList<>();

    Test executedTest = this.ruleTest(skippedTest.id, null, "finding");

    Method mergeResults = NdrValidationService.class.getDeclaredMethod("processNdr6Results",
        List.class);
    mergeResults.setAccessible(true);
    @SuppressWarnings("unchecked")
    List<Test> merged = (List<Test>) mergeResults.invoke(new NdrValidationService(),
        List.of(skippedTest, executedTest));

    assertEquals(1, merged.size());
    assertTrue(merged.get(0).ran);
    assertEquals("Canonical rule description", merged.get(0).description);
    assertEquals("rule_09-15", merged.get(0).ruleNumber);
    assertEquals("https://example.test/rule", merged.get(0).ruleUrl);
    assertEquals("Rule metadata", merged.get(0).notes);
  }

  /**
   * Builds a ran NDR rule test with one diagnostic result.
   */
  private Test ruleTest(String id, String description, String message) {
    Test test = new Test(id, description);
    test.ran = true;
    test.results = new LinkedList<>();
    TestResult result = new TestResult(id);
    result.status = TestResult.Status.error;
    result.message = message;
    test.results.add(result);
    return test;
  }

  /**
   * Invokes the private SVRL parser with a minimal document fixture.
   */
  @SuppressWarnings("unchecked")
  private List<Test> processResults(Path svrl, Path schema, String ndrKey) throws Exception {
    NdrValidationService service = new NdrValidationService();
    Method processResults = NdrValidationService.class.getDeclaredMethod("processResults",
        File.class, String.class, String.class, Document.class, XPath.class);
    processResults.setAccessible(true);
    return (List<Test>) processResults.invoke(service, svrl.toFile(), "schema.xsd", ndrKey,
        ValidationUtils.getDocument(schema.toFile()), ValidationUtils.getXpath());
  }
}
