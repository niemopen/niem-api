
package gov.niem.tools.api.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
    TestResult firstResult = new TestResult(firstTest.id);
    firstResult.status = TestResult.Status.error;
    firstResult.message = "first finding";
    firstTest.results.add(firstResult);

    gov.niem.tools.api.validation.Test secondTest =
        new gov.niem.tools.api.validation.Test("validate-ndr-rule_01-01");
    secondTest.results = new LinkedList<>();
    secondTest.ran = true;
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
    assertEquals("first finding", report.tests.get(0).results.get(0).message);
    assertEquals("second finding", report.tests.get(0).results.get(1).message);
  }
}
