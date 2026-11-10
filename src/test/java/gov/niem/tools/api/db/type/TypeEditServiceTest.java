
package gov.niem.tools.api.db.type;

import gov.niem.tools.api.db.ServiceHub;
import gov.niem.tools.api.db.model.Model;
import gov.niem.tools.api.db.namespace.Namespace;
import gov.niem.tools.api.db.steward.Steward;
import gov.niem.tools.api.db.version.Version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.transaction.Transactional;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Tests the internal, non-controller type edit service.
 */
@ActiveProfiles("test")
@Transactional
@SpringBootTest
public class TypeEditServiceTest {

  @Autowired
  private ServiceHub hub;

  @Autowired
  private TypeEditService editService;

  private Type base;
  private Type target;
  private String stewardKey;
  private String modelKey;
  private String prefix;

  /**
   * Add a small type graph used by each edit test.
   */
  @BeforeEach
  public void addFixture() throws Exception {
    String suffix = Long.toString(System.nanoTime());
    this.stewardKey = "type-edit-" + suffix;
    this.modelKey = "type-edit-" + suffix;
    this.prefix = "te" + suffix;
    Steward steward = this.hub.stewards.add(this.stewardKey);
    Model model = this.hub.models.add(steward.getStewardKey(), this.modelKey, "Type Edit",
        Model.Category.other, null);
    Version version = this.hub.versions.add(model, "1.0");
    version.setNiemVersion(version);
    this.hub.versions.repository().saveAndFlush(version);
    Namespace namespace = Namespace.builder()
        .prefix(this.prefix)
        .name("Edit Namespace")
        .category(Namespace.Category.domain)
        .uri("https://example.test/type-edit")
        .build();
    this.hub.namespaces.add(this.stewardKey, this.modelKey, "1.0", namespace);

    this.base = this.hub.types.add(this.stewardKey, this.modelKey, "1.0", this.prefix,
        "BaseType");
    this.base.setCategory(Type.Category.complex_object);
    this.base.setPattern(Type.Pattern.object);
    this.base.setDefinition("The original base.");
    this.hub.types.repository().saveAndFlush(this.base);

    this.target = this.hub.types.add(this.stewardKey, this.modelKey, "1.0", this.prefix,
        "TargetType");
    this.target.setCategory(Type.Category.complex_object);
    this.target.setPattern(Type.Pattern.object);
    this.target.setDefinition("The original target.");
    this.target.setBase(this.base);
    this.hub.types.repository().saveAndFlush(this.target);
  }

  /**
   * Verifies that preview reports a clear operation without changing persisted state.
   */
  @Test
  public void previewDoesNotChangeDatabaseAndDistinguishesNull() throws Exception {
    // An explicit null is a clear operation, while preview must leave the stored base unchanged
    TypeEditRequest request = this.request(
        Map.of("base", this.prefix + ":BaseType"), this.changes("base", null));

    TypeEditResult result = this.editService.preview(request);

    assertEquals(true, result.dryRun());
    assertEquals(this.prefix + ":BaseType", result.before().get("base"));
    assertNull(result.after().get("base"));
    Type stored = this.hub.types.findOne(this.stewardKey, this.modelKey, "1.0",
        this.prefix + ":TargetType");
    assertEquals(this.prefix + ":BaseType", this.scopedQname(stored.getBase()));
  }

  /**
   * Verifies that a patch can update both a reference and a scalar field.
   */
  @Test
  public void applySupportsBaseAndGenericDefinitionPatch() throws Exception {
    // Exercise a base change and an ordinary scalar field in one controlled patch
    Map<String, Object> expected = new HashMap<>();
    expected.put("base", this.prefix + ":BaseType");
    expected.put("definition", "The original target.");
    Map<String, Object> changes = new HashMap<>();
    changes.put("base", null);
    changes.put("definition", "The repaired target.");

    TypeEditResult result = this.editService.apply(this.request(expected, changes));

    assertEquals(false, result.dryRun());
    Type stored = this.hub.types.findOne(this.stewardKey, this.modelKey, "1.0",
        this.prefix + ":TargetType");
    assertNull(stored.getBase());
    assertEquals("The repaired target.", stored.getDefinition());
  }

  /**
   * Verifies that stale expected values prevent an edit.
   */
  @Test
  public void expectedValueMismatchPreventsChanges() {
    // A stale repair request must fail before any entity field is changed
    TypeEditRequest request = this.request(
        Map.of("base", this.prefix + ":OtherBaseType"), this.changes("base", null));

    assertThrows(IllegalStateException.class, () -> this.editService.apply(request));
    Type stored = this.hub.types.findOne(this.stewardKey, this.modelKey, "1.0",
        this.prefix + ":TargetType");
    assertEquals(this.prefix + ":BaseType", this.scopedQname(stored.getBase()));
  }

  /**
   * Verifies that multiple valid requests apply in one batch.
   */
  @Test
  public void applyAllUpdatesEachRequestInOneBatch() throws Exception {
    Type second = this.hub.types.add(this.stewardKey, this.modelKey, "1.0", this.prefix,
        "SecondTargetType");
    second.setCategory(Type.Category.complex_object);
    second.setPattern(Type.Pattern.object);
    second.setDefinition("The second original target.");
    this.hub.types.repository().saveAndFlush(second);

    TypeEditRequest firstRequest = this.request(
        Map.of("base", this.prefix + ":BaseType"), this.changes("base", null));
    Map<String, Object> secondExpected = Map.of("definition", "The second original target.");
    Map<String, Object> secondChanges = this.changes("definition", "The second repaired target.");
    TypeEditRequest secondRequest = new TypeEditRequest(this.stewardKey, this.modelKey, "1.0",
        this.prefix + ":SecondTargetType", secondExpected, secondChanges);

    // Both changes should commit together because the service exposes one batch transaction.
    List<TypeEditResult> results = this.editService.applyAll(List.of(firstRequest, secondRequest));

    assertEquals(2, results.size());
    Type firstStored = this.hub.types.findOne(this.stewardKey, this.modelKey, "1.0",
        this.prefix + ":TargetType");
    Type secondStored = this.hub.types.findOne(this.stewardKey, this.modelKey, "1.0",
        this.prefix + ":SecondTargetType");
    assertNull(firstStored.getBase());
    assertEquals("The second repaired target.", secondStored.getDefinition());
  }

  /**
   * Verifies that preview reports all entries instead of stopping at the first error.
   */
  @Test
  public void previewAllReportsEveryEntryWithoutStoppingAtFirstError() throws Exception {
    TypeEditRequest invalidRequest = this.request(
        Map.of("base", this.prefix + ":OtherBaseType"), this.changes("base", null));
    TypeEditRequest validRequest = this.request(
        Map.of("base", this.prefix + ":BaseType"), this.changes("base", null));

    // Preview mode should collect the stale request while still evaluating the valid one.
    TypeEditBatchResult report = this.editService.previewAll(
        List.of(invalidRequest, validRequest));

    assertEquals(2, report.requested());
    assertEquals(1, report.results().size());
    assertEquals(1, report.errors().size());
    assertEquals(0, report.errors().get(0).index());
    assertTrue(report.errors().get(0).message().contains("version 1.0, type "
        + this.prefix + ":TargetType"));
    assertTrue(report.errors().get(0).message().contains("proposed new value: null"));
  }

  /**
   * Create a request targeting the fixture's primary type.
   *
   * @param expected expected current field values
   * @param changes proposed field values
   * @return fixture-scoped edit request
   */
  private TypeEditRequest request(Map<String, Object> expected, Map<String, Object> changes) {
    return new TypeEditRequest(this.stewardKey, this.modelKey, "1.0",
        this.prefix + ":TargetType",
        expected, changes);
  }

  /**
   * Create a single-field change map.
   *
   * @param field field to change
   * @param value proposed value
   * @return one-field change map
   */
  private Map<String, Object> changes(String field, Object value) {
    Map<String, Object> changes = new HashMap<>();
    changes.put(field, value);
    return changes;
  }

  /**
   * Format a fixture type as a namespace-qualified name.
   *
   * @param type type to format
   * @return scoped QName
   */
  private String scopedQname(Type type) {
    return type.getNamespace().getPrefix() + ":" + type.getName();
  }

}
