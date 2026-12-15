
package gov.niem.tools.api.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies machine-readable evaluation state transitions.
 */
public class TestEvaluationStateTest {

  /**
   * Retains the legacy ran field while exposing an explicit blocked state.
   */
  @org.junit.jupiter.api.Test
  public void recordsBlockedStateWithoutMarkingTestAsRan() {
    Test test = new Test("catalog-check");
    TestResult result = new TestResult(test.id);
    result.status = TestResult.Status.error;
    test.results.add(result);
    test.markBlocked("xml_catalog_external_target");

    assertEquals(Test.EvaluationState.blocked, test.evaluationState);
    assertEquals("xml_catalog_external_target", test.reasonCode);
    assertEquals(TestResult.Status.unset, test.status);
    assertEquals(TestResult.Status.unset, result.status);
    org.junit.jupiter.api.Assertions.assertFalse(test.ran);
  }

  /**
   * Distinguishes policy exclusion from missing evaluation information.
   */
  @org.junit.jupiter.api.Test
  public void recordsNotApplicableState() {
    Test test = new Test("utility-schema-check");
    test.markNotApplicable("ndr_policy_not_applicable");

    assertEquals(Test.EvaluationState.not_applicable, test.evaluationState);
    assertEquals("ndr_policy_not_applicable", test.reasonCode);
    org.junit.jupiter.api.Assertions.assertFalse(test.ran);
  }

  /**
   * Propagates insufficient-information metadata to an existing unset result.
   */
  @org.junit.jupiter.api.Test
  public void synchronizesResultState() {
    Test test = new Test("catalog-check");
    TestResult result = new TestResult(test.id);
    test.results.add(result);
    test.markInsufficientInformation("xml_catalog_unavailable");

    assertEquals(Test.EvaluationState.insufficient_info, result.evaluationState);
    assertEquals("xml_catalog_unavailable", result.reasonCode);
    assertEquals(TestResult.Status.unset, result.status);
  }

  /**
   * Keeps an evaluator failure visible as an error while distinguishing it from a rule finding.
   */
  @org.junit.jupiter.api.Test
  public void recordsExecutionErrorAsAnUnevaluatedError() {
    Test test = new Test("ndr-check");
    TestResult result = new TestResult(test.id);
    test.results.add(result);

    test.markExecutionError("ndr_evaluator_error");

    assertEquals(Test.EvaluationState.execution_error, test.evaluationState);
    assertEquals(TestResult.Status.error, test.status);
    assertEquals(TestResult.Status.error, result.status);
    org.junit.jupiter.api.Assertions.assertFalse(test.ran);
  }
}
