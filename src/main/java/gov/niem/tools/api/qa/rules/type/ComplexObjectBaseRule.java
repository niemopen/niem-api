package gov.niem.tools.api.qa.rules.type;

import gov.niem.tools.api.db.type.Type;
import gov.niem.tools.api.qa.QaRule;
import gov.niem.tools.api.qa.QaRuleMetadata;
import gov.niem.tools.api.qa.QaScope;
import gov.niem.tools.api.validation.Test.Severity;
import gov.niem.tools.api.validation.TestResult;
import gov.niem.tools.api.validation.TestResult.Status;

import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Finds complex object types whose base type is a complex value type.
 */
@Component
public class ComplexObjectBaseRule implements QaRule {

  private static final String ID = "TYPE.BASE.COMPLEX_OBJECT";

  private static final QaRuleMetadata METADATA = new QaRuleMetadata(
      ID,
      "A complex object type must not have a complex value type as its base.",
      "type",
      "base",
      "model-structure",
      Severity.error,
      List.of(QaScope.Kind.database, QaScope.Kind.model, QaScope.Kind.version,
          QaScope.Kind.namespace, QaScope.Kind.entity, QaScope.Kind.field));

  @Override
  public QaRuleMetadata metadata() {
    return METADATA;
  }

  @Override
  public List<TestResult> evaluate(QaScope scope, List<Type> candidates) {
    return candidates.stream()
        .filter(type -> Type.Category.complex_object.equals(type.getCategory()))
        .filter(type -> type.getBase() != null
            && Type.Category.complex_value.equals(type.getBase().getCategory()))
        .map(this::toResult)
        .toList();
  }

  private TestResult toResult(Type type) {
    Type base = type.getBase();
    String baseCategory = base.getCategory() == null ? null : base.getCategory().toString();
    String baseLabel = base.getQname();
    String message = "Complex object type has a complex value base type";
    String modelVersion = type.getVersion() == null
        ? "unknown"
        : String.format("%s/%s/%s", type.getStewardKey(), type.getModelKey(),
            type.getVersionNumber());
    String namespacePrefix = type.getNamespace() == null
        ? type.getPrefix() : type.getNamespace().getPrefix();
    String comment = String.format(
        "Model/version=%s; namespace=%s; type category=%s; base category=%s; pattern=%s; "
            + "derivation=%s; child properties=%d",
        modelVersion, namespacePrefix, type.getCategory(), baseCategory, type.getPattern(),
        type.getDerivation(), type.getSubproperties() == null ? 0 : type.getSubproperties().size());

    return TestResult.builder()
        .testId(ID)
        .status(Status.error)
        .prefix(type.getPrefix())
        .entity(type.getQname())
        .entityCategory("Type")
        .message(message)
        .problemValue(baseLabel)
        .comment(comment)
        .build();
  }

}
