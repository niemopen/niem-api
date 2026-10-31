package gov.niem.tools.api.qa;

import gov.niem.tools.api.db.type.Type;
import gov.niem.tools.api.validation.TestResult;

import java.util.List;

/**
 * A single semantic QA rule over model candidates.
 */
public interface QaRule {

  /**
   * Return the stable metadata used to select and describe this rule.
   */
  QaRuleMetadata metadata();

  /**
   * Evaluate this rule over the candidates resolved for a scope.
   */
  List<TestResult> evaluate(QaScope scope, List<Type> candidates);

}
