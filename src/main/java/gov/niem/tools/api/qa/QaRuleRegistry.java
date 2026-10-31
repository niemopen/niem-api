package gov.niem.tools.api.qa;

import gov.niem.tools.api.core.exceptions.BadRequestException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Code-defined registry for vetted QA rules.
 */
@Component
public class QaRuleRegistry {

  private final Map<String, QaRule> rules;

  /**
   * Build a registry from Spring-discovered rule implementations.
   */
  public QaRuleRegistry(List<QaRule> discoveredRules) {
    this.rules = new LinkedHashMap<>();
    for (QaRule rule : discoveredRules) {
      String id = rule.metadata().id();
      if (this.rules.put(id, rule) != null) {
        throw new IllegalStateException("Duplicate QA rule ID: " + id);
      }
    }
  }

  /**
   * Return the catalog in stable rule-ID order.
   */
  public List<QaRuleMetadata> metadata() {
    return this.rules.values().stream()
        .map(QaRule::metadata)
        .sorted(Comparator.comparing(QaRuleMetadata::id))
        .toList();
  }

  /**
   * Resolve requested rules and verify that each applies to the requested scope.
   */
  public List<QaRule> resolve(List<String> requestedIds, QaScope scope) {
    if (requestedIds != null && requestedIds.isEmpty()) {
      throw new BadRequestException("ruleIds must be omitted or contain at least one rule ID");
    }

    List<QaRule> selected = new ArrayList<>();
    Set<String> selectedIds = new HashSet<>();
    if (requestedIds == null) {
      selected.addAll(this.rules.values());
    }
    else {
      for (String id : requestedIds) {
        QaRule rule = this.rules.get(id);
        if (rule == null) {
          throw new BadRequestException("Unknown QA rule ID: " + id);
        }
        if (!selectedIds.add(id)) {
          throw new BadRequestException("Duplicate QA rule ID: " + id);
        }
        selected.add(rule);
      }
    }

    for (QaRule rule : selected) {
      if (!rule.metadata().scopes().contains(scope.kind())) {
        throw new BadRequestException(String.format(
            "QA rule %s does not support %s scope", rule.metadata().id(), scope.kind()));
      }
      if (scope.kind() == QaScope.Kind.field
          && !scope.field().equals(rule.metadata().field())) {
        throw new BadRequestException(String.format(
            "QA rule %s does not support field %s", rule.metadata().id(), scope.field()));
      }
    }

    return selected;
  }

}
