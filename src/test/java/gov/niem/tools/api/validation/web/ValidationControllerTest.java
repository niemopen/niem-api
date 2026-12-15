
package gov.niem.tools.api.validation.web;

import gov.niem.tools.api.validation.TestReport;
import gov.niem.tools.api.validation.TestResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Method;
import java.util.LinkedList;
import org.junit.jupiter.api.Test;

/**
 * Verifies that validation reports are normalized consistently before serialization.
 */
public class ValidationControllerTest {

  /**
   * Removes duplicate results while preserving their first-seen order.
   */
  @Test
  public void normalizesDuplicateResults() {
    TestResult first = new TestResult("validate-xsd");
    first.status = TestResult.Status.error;
    first.message = "invalid schema";

    TestResult second = new TestResult("validate-xsd");
    second.status = TestResult.Status.warning;
    second.message = "warning";

    gov.niem.tools.api.validation.Test test =
        new gov.niem.tools.api.validation.Test("validate-xsd");
    test.results = new LinkedList<>();
    test.results.add(first);
    test.results.add(first);
    test.results.add(second);

    TestReport report = new TestReport();
    report.tests.add(test);

    ValidationController.normalizeResults(report);

    assertEquals(1, report.tests.size());
    assertEquals(2, report.tests.get(0).results.size());
    assertEquals(first, report.tests.get(0).results.get(0));
    assertEquals(second, report.tests.get(0).results.get(1));
  }

  /**
   * Merges tests with the same ID before report serialization.
   */
  @Test
  public void mergesTestsWithTheSameId() {
    gov.niem.tools.api.validation.Test firstTest =
        new gov.niem.tools.api.validation.Test("validate-ndr-rule_01-01");
    firstTest.results = new LinkedList<>();
    firstTest.status = TestResult.Status.passed;
    firstTest.severity = gov.niem.tools.api.validation.Test.Severity.info;
    firstTest.comments = "";
    firstTest.ran = true;
    firstTest.runtime = 1.25F;
    TestResult firstResult = new TestResult(firstTest.id);
    firstResult.status = TestResult.Status.error;
    firstResult.message = "first finding";
    firstTest.results.add(firstResult);

    gov.niem.tools.api.validation.Test secondTest =
        new gov.niem.tools.api.validation.Test("validate-ndr-rule_01-01");
    secondTest.results = new LinkedList<>();
    secondTest.ran = true;
    secondTest.runtime = 0.75F;
    secondTest.status = TestResult.Status.error;
    secondTest.severity = gov.niem.tools.api.validation.Test.Severity.error;
    secondTest.comments = "Validation failed";
    TestResult secondResult = new TestResult(secondTest.id);
    secondResult.status = TestResult.Status.warning;
    secondResult.message = "second finding";
    secondTest.results.add(secondResult);

    TestReport report = new TestReport();
    report.tests.add(firstTest);
    report.tests.add(secondTest);

    ValidationController.normalizeResults(report);

    assertEquals(1, report.tests.size());
    assertEquals(2, report.tests.get(0).results.size());
    assertEquals(TestResult.Status.error, report.tests.get(0).status);
    assertEquals(gov.niem.tools.api.validation.Test.Severity.error,
        report.tests.get(0).severity);
    assertEquals("Validation failed", report.tests.get(0).comments);
    org.junit.jupiter.api.Assertions.assertTrue(report.tests.get(0).ran);
    assertEquals(2F, report.tests.get(0).runtime, 0.0001F);
    assertEquals("first finding", report.tests.get(0).results.get(0).message);
    assertEquals("second finding", report.tests.get(0).results.get(1).message);
  }

  /**
   * Retains descriptive metadata supplied by a later duplicate when the first test is sparse.
   */
  @Test
  public void fillsMissingMetadataFromDuplicateTests() {
    gov.niem.tools.api.validation.Test firstTest =
        new gov.niem.tools.api.validation.Test("validate-xsd");
    firstTest.results = new LinkedList<>();

    gov.niem.tools.api.validation.Test secondTest =
        new gov.niem.tools.api.validation.Test("validate-xsd");
    secondTest.results = new LinkedList<>();
    secondTest.description = "Validate XML schemas";
    secondTest.category = "validation";
    secondTest.specUrl = "https://example.test/spec";
    secondTest.notes = "Additional validation context";

    TestReport report = new TestReport();
    report.tests.add(firstTest);
    report.tests.add(secondTest);

    ValidationController.normalizeResults(report);

    assertEquals("Validate XML schemas", report.tests.get(0).description);
    assertEquals("validation", report.tests.get(0).category);
    assertEquals("https://example.test/spec", report.tests.get(0).specUrl);
    assertEquals("Additional validation context", report.tests.get(0).notes);
  }

  /**
   * Avoids counting the same test object twice when duplicate references are normalized.
   */
  @Test
  public void doesNotDoubleCountRepeatedTestReferences() {
    gov.niem.tools.api.validation.Test test =
        new gov.niem.tools.api.validation.Test("validate-xsd");
    test.ran = true;
    test.runtime = 1.5F;
    test.results = new LinkedList<>();
    TestResult result = new TestResult(test.id);
    result.status = TestResult.Status.error;
    test.results.add(result);

    TestReport report = new TestReport();
    report.tests.add(test);
    report.tests.add(test);

    ValidationController.normalizeResults(report);

    assertEquals(1.5F, report.tests.get(0).runtime, 0.0001F);
    assertEquals(1, report.tests.get(0).results.size());
  }

  /**
   * Preserves separate tests when validators omit their test identifiers.
   */
  @Test
  public void doesNotMergeTestsWithoutIds() {
    gov.niem.tools.api.validation.Test first =
        new gov.niem.tools.api.validation.Test((String) null);
    first.results = new LinkedList<>();
    TestResult firstResult = new TestResult(null);
    firstResult.status = TestResult.Status.error;
    first.results.add(firstResult);

    gov.niem.tools.api.validation.Test second =
        new gov.niem.tools.api.validation.Test((String) null);
    second.results = new LinkedList<>();
    TestResult secondResult = new TestResult(null);
    secondResult.status = TestResult.Status.warning;
    second.results.add(secondResult);

    TestReport report = new TestReport();
    report.tests.add(first);
    report.tests.add(second);

    ValidationController.normalizeResults(report);

    assertEquals(2, report.tests.size());
    assertEquals(1, report.tests.get(0).results.size());
    assertEquals(1, report.tests.get(1).results.size());
  }

  /**
   * Preserves separate tests when validators provide blank test identifiers.
   */
  @Test
  public void doesNotMergeTestsWithBlankIds() {
    gov.niem.tools.api.validation.Test first =
        new gov.niem.tools.api.validation.Test("");
    first.results = new LinkedList<>();
    first.results.add(new TestResult(""));

    gov.niem.tools.api.validation.Test second =
        new gov.niem.tools.api.validation.Test("   ");
    second.results = new LinkedList<>();
    second.results.add(new TestResult("   "));

    TestReport report = new TestReport();
    report.tests.add(first);
    report.tests.add(second);

    ValidationController.normalizeResults(report);

    assertEquals(2, report.tests.size());
    assertEquals("", report.tests.get(0).id);
    assertEquals("   ", report.tests.get(1).id);
  }

  /**
   * Uses JSON behavior when the optional result format is absent.
   */
  @Test
  public void defaultsNullResultFormatToJson() throws Exception {
    TestReport report = new TestReport();
    ValidationController controller = new ValidationController();
    Method handleResults = ValidationController.class.getDeclaredMethod(
        "handleResults", TestReport.class, TestReport.ResultsFormat.class,
        org.springframework.web.multipart.MultipartFile.class);
    handleResults.setAccessible(true);

    Object result = handleResults.invoke(controller, report, null, null);

    assertSame(report, result);
  }
}
