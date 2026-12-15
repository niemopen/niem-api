
package gov.niem.tools.api.validation.web;

import gov.niem.tools.api.validation.TestReport;
import gov.niem.tools.api.validation.TestResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

  /**
   * Keeps per-test counters safe when a validator has not initialized its result list.
   */
  @Test
  public void countsPartiallyInitializedTestResultsSafely() {
    gov.niem.tools.api.validation.Test test =
        new gov.niem.tools.api.validation.Test("validate-xsd");
    test.results = null;

    assertEquals(0, test.countErrors());
    assertEquals(0, test.countWarnings());
    assertEquals(0, test.countInfo());
    assertEquals(0, test.countPassed());
  }

  /**
   * Initializes result collections for tests created through explicit constructors.
   */
  @Test
  public void initializesConstructedTestResults() {
    gov.niem.tools.api.validation.Test identifiedTest =
        new gov.niem.tools.api.validation.Test("validate-xsd");
    gov.niem.tools.api.validation.Test describedTest =
        new gov.niem.tools.api.validation.Test("validate-xml", "Validate XML instances");

    identifiedTest.results.add(new TestResult(identifiedTest.id));
    describedTest.results.add(new TestResult(describedTest.id));

    assertEquals(1, identifiedTest.results.size());
    assertEquals(1, describedTest.results.size());
  }

  /**
   * Avoids reporting an epoch-sized runtime when a test is ended without being started.
   */
  @Test
  public void safelyEndsTestWithoutActiveTimer() {
    gov.niem.tools.api.validation.Test test =
        new gov.niem.tools.api.validation.Test("validate-xsd");

    test.endTest();
    assertTrue(test.ran);
    assertEquals(0F, test.runtime, 0.0001F);

    test.endTest();
    assertEquals(0F, test.runtime, 0.0001F);
  }

  /**
   * Initializes explicit result constructors with the documented unset status.
   */
  @Test
  public void initializesConstructedResultStatus() {
    TestResult identifierOnly = new TestResult("validate-xsd");
    TestResult labeled = new TestResult("validate-xsd", "Schema");
    TestResult detailed = new TestResult("validate-xsd", "Schema", "xs", "value");

    assertEquals(TestResult.Status.unset, identifierOnly.status);
    assertEquals(TestResult.Status.unset, labeled.status);
    assertEquals(TestResult.Status.unset, detailed.status);
  }

  /**
   * Clears completion state when a completed test is started again.
   */
  @Test
  public void resetsRuntimeWhenTestRestarts() {
    gov.niem.tools.api.validation.Test test =
        new gov.niem.tools.api.validation.Test("validate-xsd");
    test.endTest();
    assertTrue(test.ran);

    test.startTest();

    assertFalse(test.ran);
    assertEquals(0F, test.runtime, 0.0001F);
  }

  /**
   * Counts ran tests with no meaningful result rows as passed.
   */
  @Test
  public void countsRanTestsWithOnlyNullResultsAsPassed() {
    gov.niem.tools.api.validation.Test test =
        new gov.niem.tools.api.validation.Test("validate-xsd");
    test.ran = true;
    test.results.add(null);

    TestReport report = new TestReport();
    report.tests.add(test);

    assertEquals(1, report.getPassed());
  }

  /**
   * Excludes unavailable, blocked, and not-applicable rows from conformance counters.
   */
  @Test
  public void excludesUnevaluatedStatusesFromReportCounters() {
    TestResult unavailable = new TestResult("unavailable");
    unavailable.status = TestResult.Status.error;
    unavailable.evaluationState = gov.niem.tools.api.validation.Test.EvaluationState
        .insufficient_info;
    TestResult blocked = new TestResult("blocked");
    blocked.status = TestResult.Status.warning;
    blocked.evaluationState = gov.niem.tools.api.validation.Test.EvaluationState.blocked;
    TestResult notApplicable = new TestResult("not-applicable");
    notApplicable.status = TestResult.Status.info;
    notApplicable.evaluationState = gov.niem.tools.api.validation.Test.EvaluationState
        .not_applicable;
    TestResult executionError = new TestResult("execution-error");
    executionError.status = TestResult.Status.error;
    executionError.evaluationState = gov.niem.tools.api.validation.Test.EvaluationState
        .execution_error;

    gov.niem.tools.api.validation.Test test =
        new gov.niem.tools.api.validation.Test("validation");
    test.results.add(unavailable);
    test.results.add(blocked);
    test.results.add(notApplicable);
    test.results.add(executionError);

    TestReport report = new TestReport();
    report.tests.add(test);

    assertEquals(1, report.getErrors());
    assertEquals(0, report.getWarnings());
    assertEquals(0, report.getInfo());
  }
}
