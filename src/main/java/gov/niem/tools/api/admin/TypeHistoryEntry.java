
package gov.niem.tools.api.admin;

import gov.niem.tools.api.db.type.Type;

/**
 * One historical Type snapshot and its Envers revision metadata.
 *
 * <p>{@code revisionTimestamp} is the Envers revision timestamp in milliseconds, and
 * {@code revisionType} contains the readable ADD, MOD, or DEL operation name.
 */
public record TypeHistoryEntry(
    String target,
    long revision,
    long revisionTimestamp,
    String revisionType,
    Long typeId,
    String qname,
    Long baseId,
    String baseQname,
    Type.Category category,
    Type.Derivation derivation,
    Type.Pattern pattern,
    String definition,
    String createdBy,
    String lastModifiedBy) {

}
