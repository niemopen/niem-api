
package gov.niem.tools.api.db.type;

import java.util.List;

/**
 * Aggregate result for a batch dry run.
 *
 * <p>{@code results} contains successful entries while {@code errors} identifies requests that
 * could not be previewed.
 */
public record TypeEditBatchResult(
    boolean dryRun,
    int requested,
    List<TypeEditResult> results,
    List<TypeEditBatchError> errors) {

  /**
   * Creates an immutable batch result snapshot.
   *
   * @param dryRun whether the batch was only previewed
   * @param requested number of requests received
   * @param results successful request results
   * @param errors request-level errors
   */
  public TypeEditBatchResult {
    results = List.copyOf(results);
    errors = List.copyOf(errors);
  }

}
