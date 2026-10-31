package gov.niem.tools.api.qa;

import gov.niem.tools.api.db.ServiceHub;
import gov.niem.tools.api.db.model.Model;
import gov.niem.tools.api.db.namespace.Namespace;
import gov.niem.tools.api.db.steward.Steward;
import gov.niem.tools.api.db.type.Type;
import gov.niem.tools.api.db.version.Version;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * Tests the persisted-model QA HTTP contract.
 */
@ActiveProfiles("test")
@SpringBootTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class QaControllerTest {

  @Autowired
  QaService qaService;

  @Autowired
  ServiceHub hub;

  MockMvc mockMvc;

  /**
   * Add a small persisted model used by the controller contract tests.
   */
  @BeforeAll
  public void addFixture() throws Exception {
    Steward steward = this.hub.stewards.add("qa-controller");
    Model model = this.hub.models.add(steward.getStewardKey(), "QA Controller", "QA Controller",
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
    this.hub.namespaces.add("qa-controller", "qa-controller", "1.0", namespace);
    Type base = this.hub.types.add("qa-controller", "qa-controller", "1.0", "qa",
        "QaControllerSimpleValueBaseType");
    base.setCategory(Type.Category.complex_value);
    base.setPattern(Type.Pattern.complex_value);
    this.hub.types.repository().saveAndFlush(base);

    Type object = this.hub.types.add("qa-controller", "qa-controller", "1.0", "qa",
        "QaControllerComplexValueBaseType");
    object.setCategory(Type.Category.complex_object);
    object.setPattern(Type.Pattern.object);
    object.setBase(base);
    this.hub.types.repository().saveAndFlush(object);
  }

  @BeforeEach
  public void setUp() {
    this.mockMvc = MockMvcBuilders.standaloneSetup(new QaController(this.qaService)).build();
  }

  @Test
  public void listsRules() throws Exception {
    this.mockMvc.perform(get("/qa/rules"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(jsonPath("$[?(@.id == 'TYPE.BASE.COMPLEX_OBJECT')]").exists());
  }

  @Test
  public void runsEntityRule() throws Exception {
    this.mockMvc.perform(post("/qa/runs")
            .contentType(MediaType.APPLICATION_JSON)
            .content(this.entityRequest()))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(jsonPath("$.errors").value(1))
        .andExpect(jsonPath("$.tests[0].id").value("TYPE.BASE.COMPLEX_OBJECT"))
        .andExpect(jsonPath("$.tests[0].results[0].entity")
            .value(Matchers.endsWith(":QaControllerComplexValueBaseType")));
  }

  @Test
  public void returnsCsvReport() throws Exception {
    this.mockMvc.perform(post("/qa/runs?mediaType=csv")
            .contentType(MediaType.APPLICATION_JSON)
            .content(this.entityRequest()))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.valueOf("text/csv")))
        .andExpect(content().string(Matchers.containsString("testId")))
        .andExpect(content().string(Matchers.containsString("QaControllerComplexValueBaseType")));
  }

  private String entityRequest() {
    return """
        {
          "scope": {
            "kind": "entity",
            "stewardKey": "qa-controller",
            "modelKey": "qa-controller",
            "version": "1.0",
            "namespace": "qa",
            "entity": "qa:QaControllerComplexValueBaseType"
          },
          "ruleIds": ["TYPE.BASE.COMPLEX_OBJECT"]
        }
        """;
  }

}
