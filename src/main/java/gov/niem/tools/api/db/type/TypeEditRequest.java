
package gov.niem.tools.api.db.type;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * An internal, user-friendly patch request for one persisted type.
 *
 * <p>The maps retain explicit {@code null} values so callers can distinguish clearing a field from
 * omitting it. Every changed field must also have an entry in {@code expected}, which provides the
 * optimistic-concurrency value checked before an edit is applied.
 */
public record TypeEditRequest(
    String stewardKey,
    String modelKey,
    String versionNumber,
    String typeQname,
    Map<String, Object> expected,
    Map<String, Object> changes) {

  /**
   * Copy both maps without losing entries whose value is explicitly {@code null}.
   */
  public TypeEditRequest {
    expected = copy(expected);
    changes = copy(changes);
  }

  /**
   * Preserve insertion order so preview and apply results are easy to review.
   */
  private static Map<String, Object> copy(Map<String, Object> values) {
    if (values == null) {
      return Map.of();
    }
    return Collections.unmodifiableMap(new LinkedHashMap<>(values));
  }

}
