package gov.niem.tools.api.qa;

import gov.niem.tools.api.core.exceptions.BadRequestException;
import gov.niem.tools.api.db.type.Type;
import gov.niem.tools.api.validation.Test;
import gov.niem.tools.api.validation.TestReport;
import gov.niem.tools.api.validation.TestResult;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Executes read-only model QA runs.
 */
@Service
public class QaService {

  private final QaRuleRegistry ruleRegistry;
  private final QaScopeResolver scopeResolver;

  public QaService(QaRuleRegistry ruleRegistry, QaScopeResolver scopeResolver) {
    this.ruleRegistry = ruleRegistry;
    this.scopeResolver = scopeResolver;
  }

  /**
   * Run the selected rules against the requested scope.
   */
  @Transactional(readOnly = true)
  public TestReport run(QaRequest request) throws Exception {
    if (request == null) {
      throw new BadRequestException("QA request is required");
    }

    QaScope scope = request.scope();
    List<Type> candidates = this.scopeResolver.resolve(scope);
    List<QaRule> rules = this.ruleRegistry.resolve(request.ruleIds(), scope);
    TestReport report = new TestReport();

    for (QaRule rule : rules) {
      QaRuleMetadata metadata = rule.metadata();
      Test test = new Test();
      test.startTest(metadata.severity());
      test.id = metadata.id();
      test.description = metadata.description();
      test.category = metadata.category();
      test.component = metadata.component();
      test.field = metadata.field();
      test.scope = scope.label();
      test.source = "persisted-model";

      List<TestResult> results = rule.evaluate(scope, candidates);
      test.results.addAll(results);
      test.endTest();
      report.tests.add(test);
    }

    report.setDefaultComment();
    return report;
  }

  /**
   * Return the available rule catalog.
   */
  @Transactional(readOnly = true)
  public List<QaRuleMetadata> catalog() {
    return this.ruleRegistry.metadata();
  }

}
