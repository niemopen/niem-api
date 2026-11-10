
package gov.niem.tools.api.admin;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * User-facing identifier for querying one type's Envers history.
 *
 * <p>The four values identify the current type used to locate its historical revisions.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TypeHistoryRequest(
    String stewardKey,
    String modelKey,
    String versionNumber,
    String typeQname) {

}
