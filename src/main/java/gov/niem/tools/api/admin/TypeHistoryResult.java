
package gov.niem.tools.api.admin;

import java.util.List;

/**
 * History results for one user-facing type target.
 *
 * <p>Entries are returned in ascending revision order so callers can follow the type's changes.
 */
public record TypeHistoryResult(
    String target,
    List<TypeHistoryEntry> entries) {

}
