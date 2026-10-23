package gov.niem.tools.api.search;

import gov.niem.tools.api.core.exceptions.BadRequestException;
import gov.niem.tools.api.db.ServiceHub;
import gov.niem.tools.api.db.TestData;
import gov.niem.tools.api.db.model.Model;
import gov.niem.tools.api.db.namespace.Namespace;
import gov.niem.tools.api.db.property.Property;
import gov.niem.tools.api.db.steward.Steward;
import gov.niem.tools.api.db.type.Type;
import gov.niem.tools.api.db.version.Version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.transaction.Transactional;
import java.util.List;
import java.util.stream.Collectors;
import org.hibernate.search.engine.search.query.SearchResult;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;

/**
 * Tests component searches.
 */
@ActiveProfiles("test")
@SpringBootTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class SearchTest {

  @Autowired
  SearchService searchService;

  @Autowired
  ServiceHub hub;

  Steward steward;
  Model model;
  Version version;
  Namespace namespace;

  /**
   * Add test data and create the search index.
   */
  @BeforeAll
  public void init() throws Exception {
    // Add a steward, model, version, and namespace
    steward = hub.stewards.add(TestData.Stewards.nmo());
    model = hub.models.add(TestData.Models.niem(steward));
    version = hub.versions.add(TestData.Versions.major(model, "1.0"));
    version.setNiemVersion(version);
    hub.versions.repository().saveAndFlush(version);
    namespace = hub.namespaces.add(TestData.Namespaces.domain(version, "ext"));

    // Add properties with "arm" tokens for search testing
    hub.properties.add(namespace, "ArmedServiceCategoryAbstract");
    hub.properties.add(namespace, "ArmingDelayHoursDuration");
    hub.properties.add(namespace, "SubjectArmedDescriptionText");
    hub.properties.add(namespace, "PersonArmedIndicator");

    // Add properties with "arm" substrings for search testing
    hub.properties.add(namespace, "AbuseNeglectHarmAgeText");
    hub.properties.add(namespace, "AlarmAudibleDescriptionCode");
    hub.properties.add(namespace, "AlarmAudibleIndicator");
    hub.properties.add(namespace, "AngularMeasure");
    hub.properties.add(namespace, "ArmyPatientsQuantity");
    hub.properties.add(namespace, "FarmNumberID");

    // Add additional properties
    hub.properties.add(namespace, "PersonGivenName");
    hub.properties.add(namespace, "LocationStateName");
    hub.properties.add(namespace, "FacilityLocation");
    hub.properties.add(namespace, "ItemModelName");
    hub.properties.add(namespace, "ActivityDate");
    hub.properties.add(namespace, "VehiclePrimaryColorText");

    Property abstractProperty = hub.properties.add(namespace, "AbstractPerson");
    abstractProperty.setCategory(Property.Category.abstract_element);
    hub.properties.repository().saveAndFlush(abstractProperty);

    Property attributeProperty = hub.properties.add(namespace, "PersonCode");
    attributeProperty.setCategory(Property.Category.attribute);
    hub.properties.repository().saveAndFlush(attributeProperty);

    Type dateType = hub.types.add(namespace, "DateType");
    dateType.setCategory(Type.Category.simple_value);
    dateType.setPattern(Type.Pattern.simple_value);
    hub.types.repository().saveAndFlush(dateType);

    Type personType = hub.types.add(namespace, "PersonType");
    personType.setCategory(Type.Category.complex_object);
    personType.setPattern(Type.Pattern.object);
    hub.types.repository().saveAndFlush(personType);

    searchService.runIndexer();
  }

  /**
   * Test property searches by token.
   *
   */
  @Test
  @Transactional
  public void testPropertySearchTokens() {
    String[] tokens = {"arm"};
    SearchResult<Property> results = searchService.searchProperty("1.0", tokens, null, null,
        null, null, null, null, null, null, null, 0, 100);

    List<Property> properties = results.hits();
    assertTrue(properties.size() > 0);

    List<String> names = properties.stream().map(Property::getName).collect(Collectors.toList());
    System.out.println(names.toString());

    // Check tokens exist - arm, armed, arming, etc.
    assertTrue(names.contains("ArmedServiceCategoryAbstract"));
    assertTrue(names.contains("ArmingDelayHoursDuration"));
    assertTrue(names.contains("SubjectArmedDescriptionText"));
    assertTrue(names.contains("PersonArmedIndicator"));

    // Check substring matches are not returned - harm, alarm, army, farm, etc.
    assertFalse(names.contains("AbuseNeglectHarmAgeText"));
    assertFalse(names.contains("AlarmAudibleDescriptionCode"));
    assertFalse(names.contains("AlarmAudibleIndicator"));
    assertFalse(names.contains("AngularMeasure"));
    assertFalse(names.contains("ArmyPatientsQuantity"));
    assertFalse(names.contains("FarmNumberID"));
  }

  /**
   * Test property searches by substring.
   *
   */
  @Test
  @Transactional
  public void testPropertySearchSubstrings() {
    String[] substrings = {"arm"};
    SearchResult<Property> results = searchService.searchProperty(
        "1.0", null, substrings, null, null, null, null, null, null, null, null, 0, 100);

    List<Property> properties = results.hits();
    assertTrue(properties.size() > 0);

    List<String> names = properties.stream().map(Property::getName).collect(Collectors.toList());
    System.out.println(names.toString());

    // Check tokens exist - arm, armed, arming, etc.
    assertTrue(names.contains("ArmedServiceCategoryAbstract"));
    assertTrue(names.contains("ArmingDelayHoursDuration"));
    assertTrue(names.contains("SubjectArmedDescriptionText"));
    assertTrue(names.contains("PersonArmedIndicator"));

    // Check non-token substring matches are also returned - harm, alarm, army, farm, etc.
    assertTrue(names.contains("AbuseNeglectHarmAgeText"));
    assertTrue(names.contains("AlarmAudibleDescriptionCode"));
    assertTrue(names.contains("AlarmAudibleIndicator"));
    assertTrue(names.contains("AngularMeasure"));
    assertTrue(names.contains("ArmyPatientsQuantity"));
    assertTrue(names.contains("FarmNumberID"));
  }

  @Test
  @Transactional
  public void testTypeSearchByTokenAndCategory() {
    SearchResult<Type> results = searchService.searchType("1.0", new String[] {"ext:PersonType"},
        null, null, Type.Category.complex_object, null, null, 0, 100);

    assertEquals(1, results.hits().size());
    assertEquals("PersonType", results.hits().get(0).getName());
  }

  @Test
  @Transactional
  public void testPropertyElementAndAbstractFilters() {
    SearchResult<Property> concreteElements = searchService.searchProperty("1.0", null, null,
        null, null, null, null, false, true, null, null, 0, 100);
    assertTrue(concreteElements.hits().stream().allMatch(Property::isElement));
    assertTrue(concreteElements.hits().stream().noneMatch(Property::isAbstract));

    SearchResult<Property> attributes = searchService.searchProperty("1.0", null, null, null,
        null, null, null, false, false, null, null, 0, 100);
    assertTrue(attributes.hits().stream().allMatch(Property::isAttribute));

    assertThrows(BadRequestException.class, () -> searchService.searchProperty("1.0", null,
        null, null, null, null, null, true, false, null, null, 0, 100));
  }

  @Test
  @Transactional
  public void testPaginationHeadersAndInvalidPage() {
    SearchResult<Property> results = searchService.searchProperty("1.0", null, null, null,
        null, null, null, null, null, null, null, 0, 5);
    MockHttpServletResponse response = new MockHttpServletResponse();

    searchService.setResponseHeaders(response, results, 0, 5,
        "http://localhost/v2/search/properties?page=0");

    assertEquals("18", response.getHeader("X-Total-Count"));
    assertEquals("http://localhost/v2/search/properties?page=1",
        response.getHeader("X-Page-Next"));
    assertEquals("http://localhost/v2/search/properties?page=3",
        response.getHeader("X-Page-Last"));
    assertThrows(BadRequestException.class, () -> searchService.searchProperty("1.0", null,
        null, null, null, null, null, null, null, null, null, -1, 5));
  }

}
