package gov.niem.tools.api.qa;

import gov.niem.tools.api.db.ServiceHub;
import gov.niem.tools.api.db.model.Model;
import gov.niem.tools.api.db.namespace.Namespace;
import gov.niem.tools.api.db.steward.Steward;
import gov.niem.tools.api.db.type.Type;
import gov.niem.tools.api.db.version.Version;
import gov.niem.tools.api.validation.TestReport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Tests scoped QA against the persisted NIEM model data.
 */
@ActiveProfiles("test")
@SpringBootTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class QaServiceTest {

  @Autowired
  QaService qaService;

  @Autowired
  ServiceHub hub;

  /**
   * Add a small persisted model used by the scope tests.
   */
  @BeforeAll
  public void addFixture() throws Exception {
    Steward steward = this.hub.stewards.add("qa-service");
    Model model = this.hub.models.add(steward.getStewardKey(), "QA Service", "QA Service",
        Model.Category.other, null);
    Version version = this.hub.versions.add(model, "1.0");
    version.setNiemVersion(version);
    this.hub.versions.repository().saveAndFlush(version);
    Namespace namespace = Namespace.builder()
        .prefix("qa")
        .name("QA Namespace")
        .category(Namespace.Category.domain)
        .uri("https://example.test/qa")
        .build();
    this.hub.namespaces.add("qa-service", "qa-service", "1.0", namespace);
    Type base = this.hub.types.add("qa-service", "qa-service", "1.0", "qa",
        "QaSimpleValueBaseType");
    base.setCategory(Type.Category.complex_value);
    base.setPattern(Type.Pattern.complex_value);
    this.hub.types.repository().saveAndFlush(base);

    Type object = this.hub.types.add("qa-service", "qa-service", "1.0", "qa",
        "QaComplexValueBaseType");
    object.setCategory(Type.Category.complex_object);
    object.setPattern(Type.Pattern.object);
    object.setBase(base);
    this.hub.types.repository().saveAndFlush(object);
  }

  @Test
  public void catalogListsComplexObjectBaseRule() {
    assertTrue(this.qaService.catalog().stream()
        .anyMatch(metadata -> metadata.id().equals("TYPE.BASE.COMPLEX_OBJECT")));
  }

  @Test
  public void entityScopeFindsComplexValueBaseFinding() throws Exception {
    QaRequest request = new QaRequest(
        new QaScope(QaScope.Kind.entity, "qa-service", "qa-service", "1.0", "qa",
            "qa:QaComplexValueBaseType", null),
        List.of("TYPE.BASE.COMPLEX_OBJECT"));

    TestReport report = this.qaService.run(request);

    assertEquals(1, report.getErrors());
    assertEquals(1, report.tests.size());
    assertTrue(report.tests.get(0).results.get(0).entity.endsWith(":QaComplexValueBaseType"));
    assertTrue(report.tests.get(0).results.get(0).comment
        .contains("Model/version=qa-service/qa-service/1.0; namespace=qa"));
  }

  @Test
  public void fieldScopeFindsOnlyRequestedBaseField() throws Exception {
    QaRequest request = new QaRequest(
        new QaScope(QaScope.Kind.field, "qa-service", "qa-service", "1.0", "qa",
            "qa:QaComplexValueBaseType", "base"),
        List.of("TYPE.BASE.COMPLEX_OBJECT"));

    TestReport report = this.qaService.run(request);

    assertEquals(1, report.getErrors());
    assertEquals("base", report.tests.get(0).field);
    assertTrue(report.tests.get(0).scope.endsWith("#base"));
  }

  /**
   * Verify that the same rule finds the fixture through every supported scope.
   */
  @ParameterizedTest
  @MethodSource("scopes")
  public void findsFixtureAcrossScopes(QaScope scope) throws Exception {
    TestReport report = this.qaService.run(new QaRequest(scope,
        List.of("TYPE.BASE.COMPLEX_OBJECT")));

    assertTrue(report.getTestResults().stream()
        .anyMatch(result -> result.entity.endsWith(":QaComplexValueBaseType")));
  }

  private Stream<Arguments> scopes() {
    return Stream.of(
        Arguments.of(new QaScope(QaScope.Kind.database, null, null, null, null, null, null)),
        Arguments.of(new QaScope(QaScope.Kind.model, "qa-service", "qa-service",
            null, null, null, null)),
        Arguments.of(new QaScope(QaScope.Kind.version, "qa-service", "qa-service", "1.0",
            null, null, null)),
        Arguments.of(new QaScope(QaScope.Kind.namespace, "qa-service", "qa-service", "1.0",
            "qa", null, null)),
        Arguments.of(new QaScope(QaScope.Kind.entity, "qa-service", "qa-service", "1.0",
            "qa", "qa:QaComplexValueBaseType", null)),
        Arguments.of(new QaScope(QaScope.Kind.field, "qa-service", "qa-service", "1.0",
            "qa", "qa:QaComplexValueBaseType", "base")));
  }

}
