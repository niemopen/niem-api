package gov.niem.tools.api.qa;

import gov.niem.tools.api.validation.Test.Severity;

import java.util.List;

/**
 * Describes a QA rule exposed through the rule catalog.
 */
public record QaRuleMetadata(
    String id,
    String description,
    String component,
    String field,
    String category,
    Severity severity,
    List<QaScope.Kind> scopes) {

}
