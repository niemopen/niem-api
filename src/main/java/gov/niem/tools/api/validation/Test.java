package gov.niem.tools.api.validation;

import gov.niem.tools.api.validation.TestResult.Status;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.LinkedList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;

/**
 * Information about a validation test.
 */
@Data
@RequiredArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Test {

  /**
   * Kinds of test severity (error, warning, info).
   */
  public enum Severity {
    error,
    warning,
    info
  }

  /**
   * Machine-readable outcome of the test evaluation.
   */
  public enum EvaluationState {
    evaluated,
    insufficient_info,
    blocked,
    not_applicable,
    execution_error
  }

  @Builder.Default
  public Status status = Status.unset;

  @Builder.Default
  public EvaluationState evaluationState = EvaluationState.insufficient_info;

  public String id;
  public String description;
  public Severity severity;
  public String category;
  public String component;
  public String field;
  public String comments;
  public String scope;
  public String source;
  public String specId;
  public String specUrl;
  public String ruleNumber;
  public String ruleUrl;
  public String exampleValid;
  public String exampleInvalid;
  public String exceptions;
  public String exceptionLabels;
  public String notes;
  public boolean ran;

  /** Machine-readable reason for the evaluation state. */
  public String reasonCode;

  /** Test runtime in seconds. */
  public float runtime;

  @JsonIgnore
  private long start;

  @Builder.Default
  public List<TestResult> results = new LinkedList<TestResult>();

  /**
   * Creates a test with an identifier and an empty result collection.
   *
   * @param id test identifier
   */
  public Test(String id) {
    this.id = id;
    this.results = new LinkedList<>();
  }

  /**
   * Creates a described test with an empty result collection.
   *
   * @param id test identifier
   * @param description test description
   */
  public Test(String id, String description) {
    this.id = id;
    this.description = description;
    this.results = new LinkedList<>();
  }

  /**
   * Starts the test and stores the current time for the test runtime calculation.
   */
  public void startTest() {
    this.start = System.currentTimeMillis();
    this.ran = false;
    this.status = Status.unset;
    this.evaluationState = EvaluationState.insufficient_info;
    this.reasonCode = null;
    this.runtime = 0F;
  }

  /**
   * Starts the test and stores the current time for the test runtime calculation.
   */
  public void startTest(Severity severity) {
    this.startTest();
    this.severity = severity;
  }

  /**
   * Marks the test as ran and calculates the runtime when a timer is active.
   *
   * <p>An end without a matching start is treated as an instantaneous test rather than
   * measuring the time since the epoch. Repeated calls after completion are also safe.
   */
  public void endTest() {
    long end = System.currentTimeMillis();
    this.ran = true;
    this.evaluationState = EvaluationState.evaluated;
    long elapsed = this.start > 0 ? Math.max(0L, end - this.start) : 0L;
    this.runtime = elapsed / 1000F;
    this.start = 0L;
    this.synchronizeResultState();
  }

  /**
   * Marks a test as not applicable under validation policy.
   *
   * @param reasonCode machine-readable exclusion reason
   */
  public void markNotApplicable(String reasonCode) {
    this.markUnevaluated(EvaluationState.not_applicable, reasonCode);
  }

  /**
   * Marks a test as prevented by a security or policy boundary.
   *
   * @param reasonCode machine-readable blocking reason
   */
  public void markBlocked(String reasonCode) {
    this.markUnevaluated(EvaluationState.blocked, reasonCode);
  }

  /**
   * Marks a test as lacking required input or dependency information.
   *
   * @param reasonCode machine-readable unavailability reason
   */
  public void markInsufficientInformation(String reasonCode) {
    this.markUnevaluated(EvaluationState.insufficient_info, reasonCode);
  }

  /**
   * Marks a test that started with an unexpected evaluator failure.
   *
   * @param reasonCode machine-readable execution failure reason
   */
  public void markExecutionError(String reasonCode) {
    this.ran = false;
    this.evaluationState = EvaluationState.execution_error;
    this.reasonCode = reasonCode;
    this.status = Status.error;
    this.start = 0L;
    this.synchronizeResultState();
  }

  /**
   * Marks a check that did not produce an evaluated conformance result.
   *
   * <p>Unavailable, blocked, and deliberately excluded checks use an unset status so their
   * result rows do not count as conformance failures. Execution failures are handled separately
   * because they remain reportable errors after the evaluator was invoked.
   *
   * @param state non-evaluated state to record
   * @param reasonCode machine-readable reason for the state
   */
  private void markUnevaluated(EvaluationState state, String reasonCode) {
    this.ran = false;
    this.status = Status.unset;
    this.evaluationState = state;
    this.reasonCode = reasonCode;
    this.start = 0L;
    this.synchronizeResultState();
  }

  /**
   * Propagates test evaluation metadata to all result records.
   */
  private void synchronizeResultState() {
    if (this.results == null) {
      return;
    }
    for (TestResult result : this.results) {
      if (result != null) {
        result.evaluationState = this.evaluationState;
        if (this.reasonCode != null) {
          result.reasonCode = this.reasonCode;
        }
        if (this.evaluationState == EvaluationState.execution_error) {
          result.status = Status.error;
        }
        else if (this.evaluationState != EvaluationState.evaluated) {
          result.status = Status.unset;
        }
      }
    }
  }

  public long countWarnings() {
    return this.getCount(Status.warning);
  }

  public long countErrors() {
    return this.getCount(Status.error);
  }

  public long countInfo() {
    return this.getCount(Status.info);
  }

  public long countPassed() {
    return this.getCount(Status.passed);
  }

  private long getCount(Status status) {
    if (this.results == null) {
      return 0;
    }
    return this.results
    .stream()
    .filter(result -> result != null && result.status == status)
    .count() + 0;
  }

}
