
package gov.niem.tools.api.core;

import gov.niem.tools.api.db.facet.FacetController;
import gov.niem.tools.api.db.property.PropertyController;
import gov.niem.tools.api.db.type.TypeController;
import gov.niem.tools.api.search.SearchController;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Verifies the stable pagination response and default-sort contracts.
 */
public class PaginationContractTest {

  /**
   * Confirms that Spring Data's page representation omits PageImpl implementation details.
   */
  @Test
  public void pagedModelUsesStableMetadata() throws Exception {
    PagedModel<String> model = new PagedModel<>(
        new PageImpl<>(List.of("result"), PageRequest.of(1, 2), 5));

    JsonNode json = new ObjectMapper().readTree(new ObjectMapper().writeValueAsString(model));

    assertEquals(1, json.get("content").size());
    assertEquals(2, json.get("page").get("size").asInt());
    assertEquals(5, json.get("page").get("totalElements").asInt());
    assertEquals(3, json.get("page").get("totalPages").asInt());
    assertEquals(1, json.get("page").get("number").asInt());
    assertFalse(json.has("pageable"));
    assertFalse(json.has("numberOfElements"));
  }

  /**
   * Confirms that search endpoints publish the agreed default search order.
   */
  @Test
  public void searchEndpointsDefaultToRankQname() {
    for (Method method : SearchController.class.getDeclaredMethods()) {
      if (!method.getName().contains("Search")) {
        continue;
      }

      RequestParam annotation = Arrays.stream(method.getParameters())
          .map(Parameter::getAnnotations)
          .flatMap(Arrays::stream)
          .filter(RequestParam.class::isInstance)
          .map(RequestParam.class::cast)
          .filter(parameter -> parameter.defaultValue().equals("rank_qname"))
          .findFirst()
          .orElse(null);
      assertNotNull(annotation, method.getName());
    }
  }

  /**
   * Confirms the default sort fields used by browse and relationship endpoints.
   */
  @Test
  public void browseEndpointsDeclareDefaultSorts() {
    assertDefaultSort(PropertyController.class, "getVersionProperties",
        "namespaceRank", "prefix", "name");
    assertDefaultSort(PropertyController.class, "getNamespaceProperties", "name");
    assertDefaultSort(PropertyController.class, "getNamespacePropertiesCmf", "name");
    assertDefaultSort(TypeController.class, "getVersionTypes",
        "namespaceRank", "prefix", "name");
    assertDefaultSort(TypeController.class, "getNamespaceTypes", "name");
    assertDefaultSort(TypeController.class, "getNamespaceTypesCmf", "name");
    assertDefaultSort(TypeController.class, "getTypeUsages",
        "namespaceRank", "prefix", "name");
    assertDefaultSort(FacetController.class, "getVersionFacets",
        "namespaceRank", "prefix", "typeName", "category", "value", "definition");
    assertDefaultSort(FacetController.class, "getNamespaceFacets",
        "typeName", "category", "value", "definition");
    assertDefaultSort(FacetController.class, "getTypeFacets",
        "category", "value", "definition");
    assertDefaultSort(FacetController.class, "getPropertyFacets",
        "category", "value", "definition");
    assertDefaultSort(FacetController.class, "getTypeFacetsCmf",
        "category", "value", "definition");
  }

  private void assertDefaultSort(Class<?> controller, String methodName, String... expected) {
    Method method = Arrays.stream(controller.getDeclaredMethods())
        .filter(candidate -> candidate.getName().equals(methodName))
        .findFirst()
        .orElseThrow();

    PageableDefault pageableDefault = Arrays.stream(method.getParameters())
        .map(parameter -> parameter.getAnnotation(PageableDefault.class))
        .filter(annotation -> annotation != null)
        .findFirst()
        .orElseThrow();

    assertArrayEquals(expected, pageableDefault.sort(), methodName);
  }
}
