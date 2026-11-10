
package gov.niem.tools.api.db.type;

/**
 * One request-level error collected during a batch dry run.
 *
 * <p>{@code index} is zero-based for programmatic callers; the command-line tool displays it as
 * one-based for people reviewing a repair file.
 */
public record TypeEditBatchError(
    int index,
    String target,
    String errorType,
    String message) {

}
