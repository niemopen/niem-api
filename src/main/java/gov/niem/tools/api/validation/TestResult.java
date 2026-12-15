package gov.niem.tools.api.validation;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;

/**
 * An individual test result.
 *
 * <p>Separate tests and results are useful for cases when validators are able to create
 * a separate test for each kind of issue (e.g., a property declaration without a definition).
 * Each occurrence of that issue would be recorded as a separate result.
 *
 * <p>In some cases, tests and results might not be able to be grouped and each failed test
 * will have a single result.
 */
@Data
@RequiredArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class TestResult {

  /**
   * Test result status (error, warning, info, passed, unset).
   */
  public enum Status {
    error,
    warning,
    info,
    passed,
    unset
  }

  public String testId;

  @Builder.Default
  public Status status = Status.unset;

  public String prefix;
  public String entity;
  public String entityCategory;
  public String message;
  public String location;
  public String line;
  public String column;
  public String comment;
  public String problemValue;

  /**
   * Creates an unset result for a test identifier.
   *
   * @param testId owning test identifier
   */
  public TestResult(String testId) {
    this.testId = testId;
    this.status = Status.unset;
  }

  /**
   * Creates an unset result with an entity label.
   *
   * @param testId owning test identifier
   * @param label result entity label
   */
  public TestResult(String testId, String label) {
    this.testId = testId;
    this.entity = label;
    this.status = Status.unset;
  }

  /**
   * Creates an unset result with entity and problem-value metadata.
   *
   * @param testId owning test identifier
   * @param label result entity label
   * @param prefix namespace prefix for the entity
   * @param problemValue value associated with the finding
   */
  public TestResult(String testId, String label, String prefix, String problemValue) {
    this.testId = testId;
    this.entity = label;
    this.prefix = prefix;
    this.problemValue = problemValue;
    this.status = Status.unset;
  }

  /**
   * Stores a source line, normalizing unknown negative positions.
   *
   * @param line source line number, or a negative value when unknown
   */
  public void setLine(int line) {
    this.line = line < 0 ? "n/a" : Integer.toString(line);
  }

  /**
   * Stores a source line string without changing its representation.
   *
   * @param line source line value
   */
  public void setLine(String line) {
    this.line = line;
  }

  /**
   * Stores a source column, normalizing unknown negative positions.
   *
   * @param col source column number, or a negative value when unknown
   */
  public void setColumn(int col) {
    this.column = col < 0 ? "n/a" : Integer.toString(col);
  }

  /**
   * Stores a source column string without changing its representation.
   *
   * @param col source column value
   */
  public void setColumn(String col) {
    this.column = col;
  }

}
