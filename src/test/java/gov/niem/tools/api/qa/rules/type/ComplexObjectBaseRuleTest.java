package gov.niem.tools.api.qa.rules.type;

import gov.niem.tools.api.db.type.Type;
import gov.niem.tools.api.qa.QaScope;
import gov.niem.tools.api.validation.TestResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests the complex-object base rule without a database.
 */
public class ComplexObjectBaseRuleTest {

  private final ComplexObjectBaseRule rule = new ComplexObjectBaseRule();

  @Test
  public void findsComplexValueBase() {
    Type base = type("niem-xs", "date", Type.Category.complex_value);
    Type type = type("nc", "DateType", Type.Category.complex_object);
    type.setBase(base);

    List<TestResult> results = this.rule.evaluate(scope(), List.of(type));

    assertEquals(1, results.size());
    assertEquals("nc:DateType", results.get(0).getEntity());
    assertEquals("niem-xs:date", results.get(0).getProblemValue());
    assertTrue(results.get(0).getComment().contains("base category=complex_value"));
  }

  @Test
  public void ignoresMissingBase() {
    Type type = type("nc", "UnbasedObjectType", Type.Category.complex_object);

    assertTrue(this.rule.evaluate(scope(), List.of(type)).isEmpty());
  }

  @Test
  public void ignoresObjectBase() {
    Type base = type("structures", "ObjectType", Type.Category.complex_object);
    Type type = type("nc", "PersonType", Type.Category.complex_object);
    type.setBase(base);

    assertTrue(this.rule.evaluate(scope(), List.of(type)).isEmpty());
  }

  private Type type(String prefix, String name, Type.Category category) {
    Type type = Type.builder()
        .prefix(prefix)
        .name(name)
        .category(category)
        .pattern(category == Type.Category.complex_object
            ? Type.Pattern.object : Type.Pattern.simple_value)
        .build();
    type.qname = prefix + ":" + name;
    return type;
  }

  private QaScope scope() {
    return new QaScope(QaScope.Kind.entity, "niem", "model", "5.2", "nc",
        "nc:DateType", null);
  }

}
