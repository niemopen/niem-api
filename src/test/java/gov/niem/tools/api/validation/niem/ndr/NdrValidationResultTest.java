
package gov.niem.tools.api.validation.niem.ndr;

import gov.niem.tools.api.validation.Test;
import gov.niem.tools.api.validation.TestResult;
import gov.niem.tools.api.validation.base.ValidationUtils;
import gov.niem.tools.api.validation.niem.ndr.NdrValidationService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
    assertEquals(Test.Severity.warning, skippedTest.severity);
    assertEquals("NO NDR CONFORMANCE TARGET FOUND.  UNABLE TO RUN VALIDATION TESTS.",
        skippedTest.comments);
    assertFalse(skippedTest.ran);
    assertEquals(TestResult.Status.unset, skippedTest.status);
    assertEquals(Test.EvaluationState.insufficient_info, skippedTest.evaluationState);
    assertEquals("ndr_conformance_target_missing", skippedTest.reasonCode);
    assertEquals(TestResult.Status.unset, skippedTest.results.get(0).status);
    assertEquals(Test.EvaluationState.insufficient_info,
        skippedTest.results.get(0).evaluationState);
    assertEquals("schema.xsd", skippedTest.results.get(0).location);
  }

  /**
   * Reads only contractually valid schema attribute namespaces during NDR target selection.
   */
  @org.junit.jupiter.api.Test
  public void readsSchemaAttributesByNamespace() throws Exception {
    Path schema = tempDir.resolve("namespaced-attributes.xsd");
    Files.writeString(schema, "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
        + " xmlns:ct=\"https://docs.oasis-open.org/niemopen/ns/specification/"
        + "conformanceTargets/6.0/\" xmlns:other=\"urn:other\""
        + " targetNamespace=\"urn:correct\" other:targetNamespace=\"urn:wrong\""
        + " ct:conformanceTargets=\"https://docs.oasis-open.org/niemopen/ns/specification/"
        + "NDR/6.0/#ReferenceSchemaDocument\"/>");

    Document document = ValidationUtils.getDocument(schema.toFile());
    XPath xpath = ValidationUtils.getXpath();

    assertEquals("urn:correct", ValidationUtils.getXsdRootAttributeValue(document, xpath,
        "targetNamespace"));
    assertEquals("https://docs.oasis-open.org/niemopen/ns/specification/NDR/6.0/"
        + "#ReferenceSchemaDocument", ValidationUtils.getXsdRootAttributeValue(document, xpath,
        "conformanceTargets"));
  }

  /**
   * Selects the bundled stylesheet for each supported NDR target family.
   */
  @org.junit.jupiter.api.Test
  public void selectsSupportedNdrTargetFamilies() {
    NdrValidationService service = new NdrValidationService();

    assertEquals("3.0-ref", service.selectNdrTarget(
        "http://reference.niem.gov/niem/specification/naming-and-design-rules/3.0/"
            + "#ReferenceSchemaDocument").key());
    assertEquals("5.0-ext", service.selectNdrTarget(
        "http://reference.niem.gov/niem/specification/naming-and-design-rules/5.0/"
            + "#ExtensionSchemaDocument").key());
    assertEquals("6.0-ref", service.selectNdrTarget(
        "https://docs.oasis-open.org/niemopen/ns/specification/NDR/6.0/"
            + "#ReferenceSchemaDocument").key());
    assertEquals("6.0-sub", service.selectNdrTarget(
        "https://docs.oasis-open.org/niemopen/ns/specification/NDR/6.0/"
            + "#SubsetSchemaDocument").key());
  }

  /**
   * Identifies target values that cannot be silently treated as successful validation.
   */
  @org.junit.jupiter.api.Test
  public void classifiesMissingMalformedUnknownAndUnsupportedTargets() {
    NdrValidationService service = new NdrValidationService();

    assertEquals("ndr_conformance_target_missing", service.selectNdrTarget(null).reasonCode());
    assertEquals("ndr_conformance_target_invalid", service.selectNdrTarget(
        "http://reference.niem.gov/niem/specification/naming-and-design-rules/5.0/"
            + "#ReferenceSchema").reasonCode());
    assertEquals("ndr_conformance_target_unknown", service.selectNdrTarget(
        "https://example.test/ndr/5.0/#ReferenceSchemaDocument").reasonCode());
    assertEquals("ndr_conformance_target_unsupported", service.selectNdrTarget(
        "https://docs.oasis-open.org/niemopen/ns/specification/NDR/6.0/"
            + "#MessageSchemaDocument").reasonCode());
    assertNull(service.selectNdrTarget(
        "https://docs.oasis-open.org/niemopen/ns/specification/NDR/6.0/"
            + "#MessageSchemaDocument").key());
  }

  /**
   * Refuses to choose a rule set when two different supported NDR targets are supplied.
   */
  @org.junit.jupiter.api.Test
  public void identifiesAmbiguousNdrTargets() {
    NdrValidationService service = new NdrValidationService();
    String reference = "http://reference.niem.gov/niem/specification/naming-and-design-rules/5.0/"
        + "#ReferenceSchemaDocument";
    String extension = "http://reference.niem.gov/niem/specification/naming-and-design-rules/5.0/"
        + "#ExtensionSchemaDocument";

    assertEquals("ndr_conformance_target_ambiguous",
        service.selectNdrTarget(reference + " " + extension).reasonCode());
  }

  /**
   * Keeps the supported NDR selection when an unrelated specification target is also supplied.
   */
  @org.junit.jupiter.api.Test
  public void permitsSupportedNdrTargetWithUnrelatedTarget() {
    NdrValidationService service = new NdrValidationService();
    String reference = "http://reference.niem.gov/niem/specification/naming-and-design-rules/5.0/"
        + "#ReferenceSchemaDocument";

    assertEquals("5.0-ref", service.selectNdrTarget(reference
        + " https://example.test/specification/other#SchemaDocument").key());
    assertNull(service.selectNdrTarget(reference
        + " https://example.test/specification/other#SchemaDocument").reasonCode());
  }

  /**
   * Does not select a supported rule set when a malformed NDR target is also supplied.
   */
  @org.junit.jupiter.api.Test
  public void rejectsSupportedTargetWithMalformedNdrTarget() {
    NdrValidationService service = new NdrValidationService();
    String reference = "http://reference.niem.gov/niem/specification/naming-and-design-rules/5.0/"
        + "#ReferenceSchemaDocument";
    String malformed = "http://reference.niem.gov/niem/specification/naming-and-design-rules/5.0/"
        + "#ReferenceSchema";

    assertEquals("ndr_conformance_target_invalid",
        service.selectNdrTarget(reference + " " + malformed).reasonCode());
    assertNull(service.selectNdrTarget(reference + " " + malformed).key());
  }

  /**
   * Does not select a supported rule set when an unsupported NDR target is also supplied.
   */
  @org.junit.jupiter.api.Test
  public void rejectsSupportedTargetWithUnsupportedNdrTarget() {
    NdrValidationService service = new NdrValidationService();
    String reference = "https://docs.oasis-open.org/niemopen/ns/specification/NDR/6.0/"
        + "#ReferenceSchemaDocument";
    String message = "https://docs.oasis-open.org/niemopen/ns/specification/NDR/6.0/"
        + "#MessageSchemaDocument";

    assertEquals("ndr_conformance_target_unsupported",
        service.selectNdrTarget(reference + " " + message).reasonCode());
    assertNull(service.selectNdrTarget(reference + " " + message).key());
  }

  /**
   * Retains a mixed supported and malformed target declaration as an unevaluated diagnostic.
   */
  @org.junit.jupiter.api.Test
  public void reportsMalformedMixedTargetDeclaration() throws Exception {
    String reference = "http://reference.niem.gov/niem/specification/naming-and-design-rules/5.0/"
        + "#ReferenceSchemaDocument";
    String malformed = "http://reference.niem.gov/niem/specification/naming-and-design-rules/5.0/"
        + "#ReferenceSchema";

    Test test = this.validateMixedTargetSchema(reference + " " + malformed);

    assertUnevaluatedTargetDiagnostic(test, "ndr_conformance_target_invalid");
  }

  /**
   * Retains a mixed supported and unsupported target declaration as an unevaluated diagnostic.
   */
  @org.junit.jupiter.api.Test
  public void reportsUnsupportedMixedTargetDeclaration() throws Exception {
    String reference = "https://docs.oasis-open.org/niemopen/ns/specification/NDR/6.0/"
        + "#ReferenceSchemaDocument";
    String message = "https://docs.oasis-open.org/niemopen/ns/specification/NDR/6.0/"
        + "#MessageSchemaDocument";

    Test test = this.validateMixedTargetSchema(reference + " " + message);

    assertUnevaluatedTargetDiagnostic(test, "ndr_conformance_target_unsupported");
  }

  /**
   * Runs NDR validation for a schema whose target metadata is intentionally inconsistent.
   */
  private Test validateMixedTargetSchema(String conformanceTargets) throws Exception {
    Path schema = tempDir.resolve("mixed-target-schema.xsd");
    Files.writeString(schema, "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
        + " targetNamespace=\"urn:mixed-target\" conformanceTargets=\""
        + conformanceTargets + "\"/>");

    List<Test> tests = new NdrValidationService()
        .validateXsdWithNdr(List.of(schema.toFile()), false);

    assertEquals(1, tests.size());
    return tests.get(0);
  }

  /**
   * Verifies the shared state contract for a target-selection diagnostic.
   */
  private void assertUnevaluatedTargetDiagnostic(Test test, String reasonCode) {
    assertFalse(test.ran);
    assertEquals(Test.EvaluationState.insufficient_info, test.evaluationState);
    assertEquals(TestResult.Status.unset, test.status);
    assertEquals(reasonCode, test.reasonCode);
    assertEquals(0, test.countErrors());
    assertEquals(0, test.countWarnings());
    assertEquals(0, test.countPassed());
    assertEquals(1, test.results.size());
    assertEquals(TestResult.Status.unset, test.results.get(0).status);
    assertEquals(Test.EvaluationState.insufficient_info,
        test.results.get(0).evaluationState);
    assertEquals(reasonCode, test.results.get(0).reasonCode);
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
   * Parses compact SVRL active-pattern metadata emitted on the opening element line.
   */
  @org.junit.jupiter.api.Test
  public void parsesCompactActivePatternMetadata() throws Exception {
    Path schema = tempDir.resolve("compact-schema.xsd");
    Files.writeString(schema, "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
        + " targetNamespace=\"urn:compact\"/>");
    Path svrl = tempDir.resolve("compact-results.xml");
    Files.writeString(svrl, String.join("\n",
        "<svrl:active-pattern document=\"compact-schema.xsd\" id=\"rule_compact\""
            + " name=\"Compact rule\">",
        "<svrl:fired-rule context=\"xs:schema\"/>",
        "</svrl:active-pattern>",
        "</svrl:schematron-output>"));

    List<Test> tests = this.processResults(svrl, schema, "6.0-ref");

    assertEquals(1, tests.size());
    assertEquals("rule_compact", tests.get(0).ruleNumber);
    assertEquals("Compact rule", tests.get(0).description);
    assertEquals(TestResult.Status.passed, tests.get(0).status);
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
   * Preserves namespace predicates whose URI contains path punctuation while resolving an entity.
   */
  @org.junit.jupiter.api.Test
  public void resolvesUriAwareSvrlLocation() throws Exception {
    Path schema = tempDir.resolve("uri-location.xsd");
    Files.writeString(schema, "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
        + " targetNamespace=\"urn:example/path\"><xs:element name=\"Root\"/></xs:schema>");
    Path svrl = tempDir.resolve("uri-location-results.xml");
    Files.writeString(svrl, String.join("\n",
        "   <svrl:active-pattern ",
        "   id=\"rule_uri\"",
        "   name=\"URI location rule\"",
        "   <svrl:failed-assert>",
        "      location=\"/*:schema[namespace-uri()='http://www.w3.org/2001/XMLSchema'][1]"
            + "/*:element[namespace-uri()='http://www.w3.org/2001/XMLSchema'][1]\">",
        "      <svrl:text>URI location finding</svrl:text>",
        "</svrl:failed-assert>",
        "</svrl:schematron-output>"));

    List<Test> tests = this.processResults(svrl, schema, "5.0-ref");

    assertEquals(1, tests.size());
    assertEquals("xs:element", tests.get(0).results.get(0).entityCategory);
    assertEquals("Root", tests.get(0).results.get(0).entity);
  }

  /**
   * Decodes XML entities in a URI namespace predicate before evaluating the location XPath.
   */
  @org.junit.jupiter.api.Test
  public void decodesXmlEntitiesInSvrlLocation() throws Exception {
    Path schema = tempDir.resolve("entity-location.xsd");
    Files.writeString(schema, "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
        + " xmlns:custom=\"urn:example?part=one&amp;part=two\""
        + " targetNamespace=\"urn:example?part=one&amp;part=two\"><custom:Root"
        + " name=\"Root\"/></xs:schema>");
    Path svrl = tempDir.resolve("entity-location-results.xml");
    Files.writeString(svrl, String.join("\n",
        "   <svrl:active-pattern ",
        "   id=\"rule_entity\"",
        "   name=\"Entity location rule\"",
        "   <svrl:failed-assert>",
        "      location=\"/*:schema[1]/*:Root[namespace-uri()='urn:example?part=one"
            + "&amp;part=two'][1]\">",
        "      <svrl:text>Entity location finding</svrl:text>",
        "</svrl:failed-assert>",
        "</svrl:schematron-output>"));

    List<Test> tests = this.processResults(svrl, schema, "5.0-ref");

    assertEquals(1, tests.size());
    assertEquals("custom:Root", tests.get(0).results.get(0).entityCategory);
    assertEquals("Root", tests.get(0).results.get(0).entity);
  }

  /**
   * Preserves native NDR 6.0 rule identifiers without a legacy mapping.
   */
  @org.junit.jupiter.api.Test
  public void preservesNativeNdrSixRuleIdentifiers() throws Exception {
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
    assertTrue(tests.get(0).ruleUrl.contains("niem-naming-design-rules/ndr-v6.0-ps01.html#"));
    assertFalse(tests.get(0).notes.contains("legacy rule mapping"));
    assertEquals(TestResult.Status.error, tests.get(0).status);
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
