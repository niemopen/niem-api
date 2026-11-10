
package gov.niem.tools.api.admin;

import gov.niem.tools.api.db.ServiceHub;
import gov.niem.tools.api.db.model.Model;
import gov.niem.tools.api.db.namespace.Namespace;
import gov.niem.tools.api.db.steward.Steward;
import gov.niem.tools.api.db.type.Type;
import gov.niem.tools.api.db.type.TypeEditRequest;
import gov.niem.tools.api.db.type.TypeEditService;
import gov.niem.tools.api.db.version.Version;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * Tests Envers type history after an edit transaction has committed.
 */
@ActiveProfiles("test")
@SpringBootTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class TypeHistoryServiceTest {

  @Autowired
  private ServiceHub hub;

  @Autowired
  private TypeEditService editService;

  @Autowired
  private TypeHistoryService historyService;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  private String stewardKey;
  private String modelKey;
  private String prefix;

  /**
   * Create and commit a small type graph before querying its history.
   */
  @BeforeAll
  public void addFixture() throws Exception {
    String suffix = Long.toString(System.nanoTime());
    this.stewardKey = "type-history-" + suffix;
    this.modelKey = "type-history-" + suffix;
    this.prefix = "th" + suffix;
    Steward steward = this.hub.stewards.add(this.stewardKey);
    Model model = this.hub.models.add(steward.getStewardKey(), this.modelKey, "Type History",
        Model.Category.other, null);
    Version version = this.hub.versions.add(model, "1.0");
    version.setNiemVersion(version);
    this.hub.versions.repository().saveAndFlush(version);
    Namespace namespace = Namespace.builder()
        .prefix(this.prefix)
        .name("History Namespace")
        .category(Namespace.Category.domain)
        .uri("https://example.test/type-history")
        .build();
    this.hub.namespaces.add(this.stewardKey, this.modelKey, "1.0", namespace);

    Type base = this.hub.types.add(this.stewardKey, this.modelKey, "1.0", this.prefix,
        "BaseType");
    base.setCategory(Type.Category.complex_object);
    base.setPattern(Type.Pattern.object);
    this.hub.types.repository().saveAndFlush(base);

    Type target = this.hub.types.add(this.stewardKey, this.modelKey, "1.0", this.prefix,
        "TargetType");
    target.setCategory(Type.Category.complex_object);
    target.setPattern(Type.Pattern.object);
    target.setBase(base);
    this.hub.types.repository().saveAndFlush(target);
  }

  /**
   * Verifies that an applied edit is visible as an Envers modification revision.
   */
  @Test
  public void historyIncludesEnversRevisionForAppliedChange() throws Exception {
    Map<String, Object> expected = Map.of("base", this.prefix + ":BaseType");
    Map<String, Object> changes = new HashMap<>();
    changes.put("base", null);
    TypeEditRequest editRequest = new TypeEditRequest(this.stewardKey, this.modelKey, "1.0",
        this.prefix + ":TargetType", expected, changes);

    // The history query must run after the edit transaction commits its Envers revision.
    this.editService.apply(editRequest);

    List<TypeHistoryEntry> history = this.historyService.history(new TypeHistoryRequest(
        this.stewardKey, this.modelKey, "1.0", this.prefix + ":TargetType"));

    assertTrue(history.stream().anyMatch(entry -> entry.revisionType().equals("MOD")
        && entry.baseQname() == null), history.toString());
  }

  /**
   * Remove the committed fixture so the shared test schema remains isolated for other classes.
   */
  @AfterAll
  public void removeFixture() {
    String namespaceIds = "SELECT n.id FROM test.namespace n "
        + "JOIN test.version v ON v.id = n.version_id "
        + "JOIN test.model m ON m.id = v.model_id "
        + "JOIN test.steward s ON s.id = m.steward_id "
        + "WHERE s.short_name = ? AND m.short_name = ? AND v.version_number = ? "
        + "AND n.prefix = ?";
    String versionIds = "SELECT v.id FROM test.version v "
        + "JOIN test.model m ON m.id = v.model_id "
        + "JOIN test.steward s ON s.id = m.steward_id "
        + "WHERE s.short_name = ? AND m.short_name = ? AND v.version_number = ?";
    String modelIds = "SELECT m.id FROM test.model m "
        + "JOIN test.steward s ON s.id = m.steward_id "
        + "WHERE s.short_name = ? AND m.short_name = ?";
    String stewardIds = "SELECT s.id FROM test.steward s WHERE s.short_name = ?";
    this.jdbcTemplate.update("DELETE FROM test.type_aud WHERE id IN (SELECT t.id FROM test.type t "
        + "WHERE t.namespace_id IN (" + namespaceIds + "))", this.stewardKey, this.modelKey, "1.0",
        this.prefix);
    this.jdbcTemplate.update("DELETE FROM test.type WHERE namespace_id IN (" + namespaceIds + ")",
        this.stewardKey, this.modelKey, "1.0", this.prefix);
    this.jdbcTemplate.update("DELETE FROM test.namespace_aud WHERE id IN (" + namespaceIds + ")",
        this.stewardKey, this.modelKey, "1.0", this.prefix);
    this.jdbcTemplate.update("DELETE FROM test.namespace WHERE id IN (" + namespaceIds + ")",
        this.stewardKey, this.modelKey, "1.0", this.prefix);
    this.jdbcTemplate.update("DELETE FROM test.version_aud WHERE id IN (" + versionIds + ")",
        this.stewardKey, this.modelKey, "1.0");
    this.jdbcTemplate.update("DELETE FROM test.version WHERE id IN (" + versionIds + ")",
        this.stewardKey, this.modelKey, "1.0");
    this.jdbcTemplate.update("DELETE FROM test.model_aud WHERE id IN (" + modelIds + ")",
        this.stewardKey, this.modelKey);
    this.jdbcTemplate.update("DELETE FROM test.model WHERE id IN (" + modelIds + ")",
        this.stewardKey, this.modelKey);
    this.jdbcTemplate.update("DELETE FROM test.steward_aud WHERE id IN (" + stewardIds + ")",
        this.stewardKey);
    this.jdbcTemplate.update("DELETE FROM test.steward WHERE id IN (" + stewardIds + ")",
        this.stewardKey);
  }

}
