
package gov.niem.tools.api.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedList;
import org.junit.jupiter.api.Test;

/**
 * Verifies aggregation of validation results for report serialization.
 */
public class TestReportTest {

  /**
   * Ignores incomplete tests and results while preserving counts for valid results.
   */
  @Test
  public void aggregatesPartiallyInitializedTests() {
    gov.niem.tools.api.validation.Test passedTest =
        new gov.niem.tools.api.validation.Test("validate-xsd");
    passedTest.ran = true;
    passedTest.results = null;

    TestResult errorResult = new TestResult("validate-cmf");
    errorResult.status = TestResult.Status.error;
    TestResult unsetResult = new TestResult("validate-cmf");
    unsetResult.status = null;

    gov.niem.tools.api.validation.Test errorTest =
        new gov.niem.tools.api.validation.Test("validate-cmf");
    errorTest.results = new LinkedList<>();
    errorTest.results.add(errorResult);
    errorTest.results.add(unsetResult);
    errorTest.results.add(null);

    TestReport report = new TestReport();
    report.tests.add(null);
    report.tests.add(passedTest);
    report.tests.add(errorTest);

    ValidationController.normalizeResults(report);

    assertEquals(1, report.getErrors());
    assertEquals(0, report.getWarnings());
    assertEquals(0, report.getInfo());
    assertEquals(1, report.getPassed());
    assertEquals(2, report.getTestResults().size());
  }
}
