
package gov.niem.tools.api.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedList;
import org.junit.jupiter.api.Test;

/**
 * Verifies that validation reports are normalized consistently before serialization.
 */
public class ValidationControllerTest {

  /**
   * Removes duplicate results while preserving their first-seen order.
   */
  @Test
  public void normalizesDuplicateResults() {
    TestResult first = new TestResult("validate-xsd");
    first.status = TestResult.Status.error;
    first.message = "invalid schema";

    TestResult second = new TestResult("validate-xsd");
    second.status = TestResult.Status.warning;
    second.message = "warning";

    gov.niem.tools.api.validation.Test test =
        new gov.niem.tools.api.validation.Test("validate-xsd");
    test.results = new LinkedList<>();
    test.results.add(first);
    test.results.add(first);
    test.results.add(second);

    TestReport report = new TestReport();
    report.tests.add(test);

    ValidationController.normalizeResults(report);

    assertEquals(1, report.tests.size());
    assertEquals(2, report.tests.get(0).results.size());
    assertEquals(first, report.tests.get(0).results.get(0));
    assertEquals(second, report.tests.get(0).results.get(1));
  }
}
