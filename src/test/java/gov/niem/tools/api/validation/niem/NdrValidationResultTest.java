
package gov.niem.tools.api.validation.niem;

import gov.niem.tools.api.validation.Test;
import gov.niem.tools.api.validation.TestResult;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies NDR rule result finalization.
 */
public class NdrValidationResultTest {

  /**
   * Records a passed result when an executed rule has no findings.
   */
  @org.junit.jupiter.api.Test
  public void addsPassedResultForRuleWithoutFindings() {
    Test ruleTest = new Test("validate-ndr-rule_04-04");

    NdrValidationService.addPassedResult(ruleTest, "schema.xsd");

    assertEquals(TestResult.Status.passed, ruleTest.status);
    assertEquals(Test.Severity.info, ruleTest.severity);
    assertEquals(1, ruleTest.results.size());
    assertEquals(TestResult.Status.passed, ruleTest.results.get(0).status);
    assertEquals("schema.xsd", ruleTest.results.get(0).location);
  }
}
