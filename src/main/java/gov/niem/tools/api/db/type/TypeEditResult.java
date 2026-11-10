
package gov.niem.tools.api.db.type;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Result returned by an internal type edit preview or application.
 *
 * <p>A dry-run result contains proposed values in {@code after}; an applied result contains the
 * values recorded immediately around the database update.
 */
public record TypeEditResult(
    String target,
    boolean dryRun,
    Map<String, Object> before,
    Map<String, Object> after) {

  /**
   * Prevent callers from changing the recorded result after the transaction completes.
   */
  public TypeEditResult {
    before = immutableCopy(before);
    after = immutableCopy(after);
  }

  /**
   * Retain the field order used by the request in command output.
   */
  private static Map<String, Object> immutableCopy(Map<String, Object> values) {
    return Collections.unmodifiableMap(new LinkedHashMap<>(values));
  }

}
