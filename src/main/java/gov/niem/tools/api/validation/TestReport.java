package gov.niem.tools.api.validation;

import gov.niem.tools.api.validation.TestResult.Status;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.LinkedList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;

/**
 * A test report that consists of a list of tests that may (or may not) have been run.
 */
@Data
@RequiredArgsConstructor
@AllArgsConstructor
@Builder
public class TestReport {

  /**
   * Supported formats for the validation results file (e.g., json, csv)
   */
  public enum ResultsFormat {
    json,
    csv;
  }

  @Builder.Default
  public List<Test> tests = new LinkedList<Test>();

  // public String[] issuePrefixes;

  @JsonProperty("comment")
  public String comment;

  /**
   * Consolidates results from each test into a single test result list.
   */
  @JsonIgnore
  public List<TestResult> getTestResults() {
    List<TestResult> testResults = new LinkedList<TestResult>();
    if (this.tests == null) {
      return testResults;
    }
    for (Test test : this.tests) {
      if (test == null || test.results == null) {
        continue;
      }
      for (TestResult testResult : test.results) {
        if (testResult != null) {
          testResults.add(testResult);
        }
      }
    }
    return testResults;
  }

  @JsonProperty("errors")
  public long getErrors() {
    return this.getCount(Status.error);
  }

  @JsonProperty("warnings")
  public long getWarnings() {
    return this.getCount(Status.warning);
  }

  @JsonProperty("info")
  public long getInfo() {
    return this.getCount(Status.info);
  }

  /**
   * Returns the number of tests with a passed result plus the number of
   * tests that ran with zero results.
   */
  @JsonProperty("passed")
  public long getPassed() {
    long count = this.getCount(Status.passed);
    if (this.tests == null) {
      return count;
    }
    count += this.tests.stream()
        .filter(test -> test != null && test.ran
            && (test.results == null
                || test.results.stream().noneMatch(testResult -> testResult != null)))
        .count();
    return count;
  }

  private long getCount(TestResult.Status status) {
    return this.getTestResults()
    .stream()
    .filter(testResult -> testResult.status == status && this.isCountable(testResult))
    .count() + 0;
  }

  /**
   * Determines whether a result contributes to report status counters.
   *
   * <p>A missing evaluation state is treated as evaluated for compatibility with older result
   * producers. Explicitly unavailable, blocked, and not-applicable results are excluded, while
   * execution errors remain countable as errors.
   *
   * @param result result row to inspect
   * @return true when the result contributes to a status counter
   */
  private boolean isCountable(TestResult result) {
    return result.evaluationState == null
        || result.evaluationState == Test.EvaluationState.evaluated
        || result.evaluationState == Test.EvaluationState.execution_error;
  }

  public void setDefaultComment() {
    this.comment = String.format("Errors: %d.  Warnings: %d.  Info: %d.  Passed: %d.",
      this.getErrors(), this.getWarnings(), this.getInfo(), this.getPassed());
  }

}
