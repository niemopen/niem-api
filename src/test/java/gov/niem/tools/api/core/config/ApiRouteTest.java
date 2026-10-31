
package gov.niem.tools.api.core.config;

import gov.niem.tools.api.db.facet.Facet;
import gov.niem.tools.api.db.model.Model;
import gov.niem.tools.api.db.namespace.Namespace;
import gov.niem.tools.api.db.property.Property;
import gov.niem.tools.api.db.steward.Steward;
import gov.niem.tools.api.db.subproperty.Subproperty;
import gov.niem.tools.api.db.type.Type;
import gov.niem.tools.api.db.version.Version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Verifies that entity links use the configured public API base URL.
 */
public class ApiRouteTest {

  /**
   * Checks every entity route and the route fields in relationship summaries.
   */
  @ParameterizedTest
  @ValueSource(strings = {
      "http://localhost:8080/v2",
      "https://staging.example.test/v2",
      "https://api.niemopen.org/v2"
  })
  public void entityRoutesUseConfiguredBaseUrl(String baseUrl) {
    new Config(
        baseUrl,
        "draft",
        "1.0",
        "https://example.com/cmf",
        "tool",
        "http://localhost:3000");
    RouteGraph graph = createRouteGraph();

    assertEquals(baseUrl + "/stewards/niem", graph.steward.getRoute());
    assertEquals(baseUrl + "/stewards/niem/models/model", graph.model.getRoute());
    assertEquals(
        baseUrl + "/stewards/niem/models/model/versions/5.2", graph.version.getRoute());
    assertEquals(
        baseUrl + "/stewards/niem/models/model/versions/5.2/namespaces/nc",
        graph.namespace.getRoute());
    assertEquals(
        baseUrl + "/stewards/niem/models/model/versions/5.2/properties/nc:PersonName",
        graph.property.getRoute());
    assertEquals(
        baseUrl + "/stewards/niem/models/model/versions/5.2/types/nc:PersonType",
        graph.type.getRoute());
    assertEquals(
        baseUrl + "/stewards/niem/models/model/versions/5.2/types/nc:PersonType/"
            + "subproperties/nc:PersonName",
        graph.subproperty.getRoute());
    assertEquals(
        baseUrl + "/stewards/niem/models/model/versions/5.2/types/nc:PersonType/enumeration/person",
        graph.facet.getRoute());

    assertRoute(graph.model.getStewardSummary(), baseUrl + "/stewards/niem");
    assertRoute(graph.version.getModelSummary(), baseUrl + "/stewards/niem/models/model");
    assertRoute(
        graph.property.getNamespaceSummary(),
        baseUrl + "/stewards/niem/models/model/versions/5.2/namespaces/nc");
    assertRoute(
        graph.property.getTypeSummary(),
        baseUrl + "/stewards/niem/models/model/versions/5.2/types/nc:PersonType");
    assertRoute(
        graph.subproperty.getPropertySummary(),
        baseUrl + "/stewards/niem/models/model/versions/5.2/properties/nc:PersonName");
  }

  /**
   * Checks that local and staging links never fall back to the production host.
   */
  @ParameterizedTest
  @ValueSource(strings = {
      "http://localhost:8080/v2",
      "https://staging.example.test/v2"
  })
  public void nonProductionRoutesDoNotPointToProduction(String baseUrl) {
    new Config(
        baseUrl,
        "draft",
        "1.0",
        "https://example.com/cmf",
        "tool",
        "http://localhost:3000");
    RouteGraph graph = createRouteGraph();

    assertFalse(graph.type.getRoute().startsWith("https://api.niemopen.org/v2/"));
    assertTrue(graph.type.getRoute().startsWith(baseUrl + "/"));
  }

  private void assertRoute(Map<String, String> summary, String expectedRoute) {
    assertEquals(expectedRoute, summary.get("route"));
  }

  private RouteGraph createRouteGraph() {
    Steward steward = new Steward();
    steward.setStewardKey("niem");

    Model model = new Model();
    model.setModelKey("model");
    model.setSteward(steward);

    Version version = new Version();
    version.setVersionNumber("5.2");
    version.setModel(model);
    version.setNiemVersion(version);

    Namespace namespace = new Namespace();
    namespace.setPrefix("nc");
    namespace.setVersion(version);
    namespace.setCategory(Namespace.Category.core);

    Type type = new Type();
    type.setName("PersonType");
    type.setQname("nc:PersonType");
    type.setNamespace(namespace);
    type.setCategory(Type.Category.complex_object);

    Property property = new Property();
    property.setName("PersonName");
    property.setQname("nc:PersonName");
    property.setNamespace(namespace);
    property.setType(type);

    Subproperty subproperty = new Subproperty();
    subproperty.setType(type);
    subproperty.setProperty(property);
    subproperty.setPropertyQname("nc:PersonName");

    Facet facet = new Facet();
    facet.setType(type);
    facet.setCategory(Facet.Category.enumeration);
    facet.setValue("person");

    return new RouteGraph(steward, model, version, namespace, property, type, subproperty, facet);
  }

  private record RouteGraph(
      Steward steward,
      Model model,
      Version version,
      Namespace namespace,
      Property property,
      Type type,
      Subproperty subproperty,
      Facet facet) {
  }
}
