package gov.niem.tools.api.qa;

import java.util.List;

/**
 * Request to run model QA rules.
 */
public record QaRequest(QaScope scope, List<String> ruleIds) {

}
