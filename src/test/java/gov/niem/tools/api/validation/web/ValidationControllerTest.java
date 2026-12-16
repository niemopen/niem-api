
package gov.niem.tools.api.validation.web;

import gov.niem.tools.api.validation.TestReport;
import gov.niem.tools.api.validation.TestResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.LinkedList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.multipart.MultipartFile;

/**
 * Verifies that validation reports are normalized consistently before serialization.
 */
public class ValidationControllerTest {

  /**
   * Removes duplicate results while preserving their first-seen order.
   */
  @Test
  public void normalizesDuplicateResults() {
    TestResult first = new TestResult("validate-xsd");
    first.status = TestResult.Status.error;
    first.message = "invalid schema";

    TestResult second = new TestResult("validate-xsd");
    second.status = TestResult.Status.warning;
    second.message = "warning";

    gov.niem.tools.api.validation.Test test =
        new gov.niem.tools.api.validation.Test("validate-xsd");
    test.results = new LinkedList<>();
    test.results.add(first);
    test.results.add(first);
    test.results.add(second);

    TestReport report = new TestReport();
    report.tests.add(test);

    ValidationController.normalizeResults(report);

    assertEquals(1, report.tests.size());
    assertEquals(2, report.tests.get(0).results.size());
    assertEquals(first, report.tests.get(0).results.get(0));
    assertEquals(second, report.tests.get(0).results.get(1));
  }

  /**
   * Merges tests with the same ID before report serialization.
   */
  @Test
  public void mergesTestsWithTheSameId() {
    gov.niem.tools.api.validation.Test firstTest =
        new gov.niem.tools.api.validation.Test("validate-ndr-rule_01-01");
    firstTest.results = new LinkedList<>();
    firstTest.status = TestResult.Status.passed;
    firstTest.severity = gov.niem.tools.api.validation.Test.Severity.info;
    firstTest.comments = "";
    firstTest.ran = true;
    firstTest.runtime = 1.25F;
    TestResult firstResult = new TestResult(firstTest.id);
    firstResult.status = TestResult.Status.error;
    firstResult.message = "first finding";
    firstTest.results.add(firstResult);

    gov.niem.tools.api.validation.Test secondTest =
        new gov.niem.tools.api.validation.Test("validate-ndr-rule_01-01");
    secondTest.results = new LinkedList<>();
    secondTest.ran = true;
    secondTest.runtime = 0.75F;
    secondTest.status = TestResult.Status.error;
    secondTest.severity = gov.niem.tools.api.validation.Test.Severity.error;
    secondTest.comments = "Validation failed";
    TestResult secondResult = new TestResult(secondTest.id);
    secondResult.status = TestResult.Status.warning;
    secondResult.message = "second finding";
    secondTest.results.add(secondResult);

    TestReport report = new TestReport();
    report.tests.add(firstTest);
    report.tests.add(secondTest);

    ValidationController.normalizeResults(report);

    assertEquals(1, report.tests.size());
    assertEquals(2, report.tests.get(0).results.size());
    assertEquals(TestResult.Status.error, report.tests.get(0).status);
    assertEquals(gov.niem.tools.api.validation.Test.Severity.error,
        report.tests.get(0).severity);
    assertEquals("Validation failed", report.tests.get(0).comments);
    org.junit.jupiter.api.Assertions.assertTrue(report.tests.get(0).ran);
    assertEquals(2F, report.tests.get(0).runtime, 0.0001F);
    assertEquals("first finding", report.tests.get(0).results.get(0).message);
    assertEquals("second finding", report.tests.get(0).results.get(1).message);
  }

  /**
   * Retains descriptive metadata supplied by a later duplicate when the first test is sparse.
   */
  @Test
  public void fillsMissingMetadataFromDuplicateTests() {
    gov.niem.tools.api.validation.Test firstTest =
        new gov.niem.tools.api.validation.Test("validate-xsd");
    firstTest.results = new LinkedList<>();

    gov.niem.tools.api.validation.Test secondTest =
        new gov.niem.tools.api.validation.Test("validate-xsd");
    secondTest.results = new LinkedList<>();
    secondTest.description = "Validate XML schemas";
    secondTest.category = "validation";
    secondTest.specUrl = "https://example.test/spec";
    secondTest.notes = "Additional validation context";

    TestReport report = new TestReport();
    report.tests.add(firstTest);
    report.tests.add(secondTest);

    ValidationController.normalizeResults(report);

    assertEquals("Validate XML schemas", report.tests.get(0).description);
    assertEquals("validation", report.tests.get(0).category);
    assertEquals("https://example.test/spec", report.tests.get(0).specUrl);
    assertEquals("Additional validation context", report.tests.get(0).notes);
  }

  /**
   * Avoids counting the same test object twice when duplicate references are normalized.
   */
  @Test
  public void doesNotDoubleCountRepeatedTestReferences() {
    gov.niem.tools.api.validation.Test test =
        new gov.niem.tools.api.validation.Test("validate-xsd");
    test.ran = true;
    test.runtime = 1.5F;
    test.results = new LinkedList<>();
    TestResult result = new TestResult(test.id);
    result.status = TestResult.Status.error;
    test.results.add(result);

    TestReport report = new TestReport();
    report.tests.add(test);
    report.tests.add(test);

    ValidationController.normalizeResults(report);

    assertEquals(1.5F, report.tests.get(0).runtime, 0.0001F);
    assertEquals(1, report.tests.get(0).results.size());
  }

  /**
   * Preserves separate tests when validators omit their test identifiers.
   */
  @Test
  public void doesNotMergeTestsWithoutIds() {
    gov.niem.tools.api.validation.Test first =
        new gov.niem.tools.api.validation.Test((String) null);
    first.results = new LinkedList<>();
    TestResult firstResult = new TestResult(null);
    firstResult.status = TestResult.Status.error;
    first.results.add(firstResult);

    gov.niem.tools.api.validation.Test second =
        new gov.niem.tools.api.validation.Test((String) null);
    second.results = new LinkedList<>();
    TestResult secondResult = new TestResult(null);
    secondResult.status = TestResult.Status.warning;
    second.results.add(secondResult);

    TestReport report = new TestReport();
    report.tests.add(first);
    report.tests.add(second);

    ValidationController.normalizeResults(report);

    assertEquals(2, report.tests.size());
    assertEquals(1, report.tests.get(0).results.size());
    assertEquals(1, report.tests.get(1).results.size());
  }

  /**
   * Preserves separate tests when validators provide blank test identifiers.
   */
  @Test
  public void doesNotMergeTestsWithBlankIds() {
    gov.niem.tools.api.validation.Test first =
        new gov.niem.tools.api.validation.Test("");
    first.results = new LinkedList<>();
    first.results.add(new TestResult(""));

    gov.niem.tools.api.validation.Test second =
        new gov.niem.tools.api.validation.Test("   ");
    second.results = new LinkedList<>();
    second.results.add(new TestResult("   "));

    TestReport report = new TestReport();
    report.tests.add(first);
    report.tests.add(second);

    ValidationController.normalizeResults(report);

    assertEquals(2, report.tests.size());
    assertEquals("", report.tests.get(0).id);
    assertEquals("   ", report.tests.get(1).id);
  }

  /**
   * Uses JSON behavior when the optional result format is absent.
   */
  @Test
  public void defaultsNullResultFormatToJson() throws Exception {
    TestReport report = new TestReport();
    ValidationController controller = new ValidationController();
    Method handleResults = ValidationController.class.getDeclaredMethod(
        "handleResults", TestReport.class, TestReport.ResultsFormat.class,
        org.springframework.web.multipart.MultipartFile.class);
    handleResults.setAccessible(true);

    Object result = handleResults.invoke(controller, report, null, null);

    assertSame(report, result);
  }

  /**
   * Preserves insufficient-information metadata in the JSON validation contract.
   */
  @Test
  public void serializesNdrDiagnosticStateAsJson() throws Exception {
    TestReport report = this.createInsufficientInformationReport();

    ValidationController.normalizeResults(report);
    report.setDefaultComment();
    JsonNode json = new ObjectMapper().readTree(new ObjectMapper().writeValueAsString(report));
    JsonNode test = json.get("tests").get(0);

    assertEquals("insufficient_info", test.get("evaluationState").asText());
    assertEquals("ndr_conformance_target_missing", test.get("reasonCode").asText());
    assertEquals("unset", test.get("status").asText());
    assertTrue(!test.get("ran").asBoolean());
    JsonNode result = test.get("results").get(0);
    assertEquals("insufficient_info", result.get("evaluationState").asText());
    assertEquals("ndr_conformance_target_missing", result.get("reasonCode").asText());
    assertEquals("unset", result.get("status").asText());
    assertEquals(0, json.get("errors").asInt());
    assertEquals(0, json.get("warnings").asInt());
    assertEquals(0, json.get("info").asInt());
    assertEquals(0, json.get("passed").asInt());
  }

  /**
   * Preserves insufficient-information metadata in the CSV validation contract.
   */
  @Test
  public void serializesNdrDiagnosticStateAsCsv() throws Exception {
    TestReport report = this.createInsufficientInformationReport();
    ValidationController.normalizeResults(report);
    report.setDefaultComment();

    gov.niem.tools.api.validation.base.ValidationService service =
        new gov.niem.tools.api.validation.base.ValidationService();
    ResponseEntity<byte[]> response = service.returnResultsAsCsv(report,
        new MockMultipartFile("file", "schema.xsd", "application/xml", new byte[0]));
    String csv = new String(response.getBody(), StandardCharsets.UTF_8);

    assertTrue(csv.contains("evaluationState"));
    assertTrue(csv.contains("reasonCode"));
    assertTrue(csv.contains("unset"), csv);
    assertTrue(csv.contains("insufficient_info"), csv);
    assertTrue(csv.contains("ndr_conformance_target_missing"), csv);
    assertEquals(0, report.getErrors());
    assertEquals(0, report.getWarnings());
    assertEquals(0, report.getInfo());
    assertEquals(0, report.getPassed());
  }

  /**
   * Preserves NDR diagnostic metadata through the JSON multipart endpoint.
   */
  @Test
  public void returnsNdrDiagnosticStateFromJsonEndpoint() throws Exception {
    gov.niem.tools.api.validation.niem.NiemValidationService niemService =
        mock(gov.niem.tools.api.validation.niem.NiemValidationService.class);
    when(niemService.validateXsdWithNdr(any(MultipartFile.class)))
        .thenReturn(new LinkedList<>(java.util.List.of(this.createInsufficientInformationTest())));

    ValidationController controller = this.createHttpController(niemService,
        new gov.niem.tools.api.validation.base.ValidationService());
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    MockMultipartFile schema = new MockMultipartFile("file", "schema.xsd",
        MediaType.APPLICATION_XML_VALUE, "<xs:schema/>".getBytes(StandardCharsets.UTF_8));

    mockMvc.perform(multipart("/validation/schemas/ndr").file(schema))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(jsonPath("$.tests[0].evaluationState").value("insufficient_info"))
        .andExpect(jsonPath("$.tests[0].reasonCode")
            .value("ndr_conformance_target_missing"))
        .andExpect(jsonPath("$.tests[0].status").value("unset"))
        .andExpect(jsonPath("$.tests[0].ran").value(false))
        .andExpect(jsonPath("$.tests[0].results[0].evaluationState")
            .value("insufficient_info"))
        .andExpect(jsonPath("$.tests[0].results[0].status").value("unset"))
        .andExpect(jsonPath("$.errors").value(0))
        .andExpect(jsonPath("$.warnings").value(0))
        .andExpect(jsonPath("$.info").value(0))
        .andExpect(jsonPath("$.passed").value(0));
  }

  /**
   * Preserves NDR diagnostic metadata through the CSV multipart endpoint.
   */
  @Test
  public void returnsNdrDiagnosticStateFromCsvEndpoint() throws Exception {
    gov.niem.tools.api.validation.niem.NiemValidationService niemService =
        mock(gov.niem.tools.api.validation.niem.NiemValidationService.class);
    when(niemService.validateXsdWithNdr(any(MultipartFile.class)))
        .thenReturn(new LinkedList<>(java.util.List.of(this.createInsufficientInformationTest())));

    ValidationController controller = this.createHttpController(niemService,
        new gov.niem.tools.api.validation.base.ValidationService());
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    MockMultipartFile schema = new MockMultipartFile("file", "schema.xsd",
        MediaType.APPLICATION_XML_VALUE, "<xs:schema/>".getBytes(StandardCharsets.UTF_8));

    String csv = mockMvc.perform(multipart("/validation/schemas/ndr")
            .file(schema)
            .param("mediaType", "csv"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.valueOf("text/csv")))
        .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

    assertTrue(csv.contains("evaluationState"), csv);
    assertTrue(csv.contains("reasonCode"), csv);
    assertTrue(csv.contains("insufficient_info"), csv);
    assertTrue(csv.contains("ndr_conformance_target_missing"), csv);
    assertTrue(csv.contains("unset"), csv);
  }

  /**
   * Preserves missing archive catalog targets through the real XML Catalog ZIP endpoint.
   */
  @Test
  public void returnsMissingArchiveCatalogTargetFromJsonEndpoint() throws Exception {
    ValidationController controller = this.createXmlCatalogHttpController();
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller).build();

    MvcResult response = mockMvc.perform(multipart("/validation/xml-catalog")
            .file(this.createXmlCatalogArchive("urn:missing", "missing.xsd", null)))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andReturn();

    JsonNode report = new ObjectMapper().readTree(response.getResponse().getContentAsString());
    JsonNode targetTest = this.findTest(report, "xml_catalog_target_resolution");
    assertNotNull(targetTest);
    assertEquals("xml_catalog_missing_target",
        targetTest.get("results").get(0).get("reasonCode").asText());
    assertEquals("error", targetTest.get("results").get(0).get("status").asText());
    assertEquals(1, report.get("errors").asInt());
  }

  /**
   * Preserves namespace mismatch diagnostics through the real XML Catalog ZIP CSV endpoint.
   */
  @Test
  public void returnsArchiveCatalogNamespaceMismatchFromCsvEndpoint() throws Exception {
    ValidationController controller = this.createXmlCatalogHttpController();
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller).build();

    String csv = mockMvc.perform(multipart("/validation/xml-catalog")
            .file(this.createXmlCatalogArchive("urn:declared", "schema.xsd", "urn:actual"))
            .param("mediaType", "csv"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.valueOf("text/csv")))
        .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

    assertTrue(csv.contains("xml_catalog_namespace_mismatch"), csv);
    assertTrue(csv.contains("error"), csv);
  }

  /**
   * Preserves archive catalog and NDR diagnostics through the JSON message-specification route.
   */
  @Test
  public void returnsArchiveDiagnosticsFromMessageSpecificationJsonEndpoint() throws Exception {
    ValidationController controller = this.createArchiveHttpController();
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller).build();

    MvcResult response = mockMvc.perform(multipart("/validation/message-specification")
            .file(this.createMessageSpecificationArchive()))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andReturn();

    JsonNode report = new ObjectMapper().readTree(response.getResponse().getContentAsString());
    JsonNode catalogTest = this.findTest(report, "xml_catalog_target_resolution");
    JsonNode ndrTest = this.findTest(report, "validate-ndr");
    assertNotNull(catalogTest);
    assertEquals("xml_catalog_archive_escape",
        catalogTest.get("results").get(0).get("reasonCode").asText());
    assertNotNull(ndrTest);
    assertEquals("insufficient_info", ndrTest.get("evaluationState").asText());
    assertEquals("ndr_conformance_target_missing", ndrTest.get("reasonCode").asText());
    assertEquals("unset", ndrTest.get("status").asText());
    assertEquals(1, report.get("errors").asInt());
  }

  /**
   * Preserves archive catalog and NDR diagnostics through the CSV message-specification route.
   */
  @Test
  public void returnsArchiveDiagnosticsFromMessageSpecificationCsvEndpoint() throws Exception {
    ValidationController controller = this.createArchiveHttpController();
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller).build();

    String csv = mockMvc.perform(multipart("/validation/message-specification")
            .file(this.createMessageSpecificationArchive())
            .param("mediaType", "csv"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.valueOf("text/csv")))
        .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

    assertTrue(csv.contains("xml_catalog_archive_escape"), csv);
    assertTrue(csv.contains("ndr_conformance_target_missing"), csv);
    assertTrue(csv.contains("insufficient_info"), csv);
    assertTrue(csv.contains("unset"), csv);
  }

  /**
   * Fails closed when an archive schema mixes a supported NDR target with malformed NDR metadata.
   */
  @Test
  public void reportsMalformedMixedNdrTargetFromArchiveJsonEndpoint() throws Exception {
    ValidationController controller = this.createTargetArchiveHttpController();
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    String referenceTarget = "http://reference.niem.gov/niem/specification/"
        + "naming-and-design-rules/5.0/#ReferenceSchemaDocument";
    String malformedTarget = "http://reference.niem.gov/niem/specification/"
        + "naming-and-design-rules/5.0/#ReferenceSchema";

    MvcResult response = mockMvc.perform(multipart("/validation/message-specification")
            .file(this.createTargetArchive(referenceTarget + " " + malformedTarget)))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andReturn();

    JsonNode report = new ObjectMapper().readTree(response.getResponse().getContentAsString());
    JsonNode ndrTest = this.findTest(report, "validate-ndr");
    assertNotNull(ndrTest);
    assertEquals("insufficient_info", ndrTest.get("evaluationState").asText());
    assertEquals("ndr_conformance_target_invalid", ndrTest.get("reasonCode").asText());
    assertEquals("unset", ndrTest.get("status").asText());
    assertEquals(false, ndrTest.get("ran").asBoolean());
    assertEquals(0, report.get("errors").asInt());
  }

  /**
   * Keeps a missing NDR target as an unevaluated archive diagnostic rather than a failure.
   */
  @Test
  public void reportsMissingNdrTargetFromArchiveCsvEndpoint() throws Exception {
    ValidationController controller = this.createTargetArchiveHttpController();
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller).build();

    String csv = mockMvc.perform(multipart("/validation/message-specification")
            .file(this.createTargetArchive(null))
            .param("mediaType", "csv"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.valueOf("text/csv")))
        .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

    assertTrue(csv.contains("ndr_conformance_target_missing"), csv);
    assertTrue(csv.contains("insufficient_info"), csv);
    assertTrue(csv.contains("unset"), csv);
  }

  /**
   * Allows a supported NDR target to coexist with an unrelated specification target in an archive.
   */
  @Test
  public void evaluatesSupportedNdrTargetWithUnrelatedArchiveTarget() throws Exception {
    ValidationController controller = this.createTargetArchiveHttpController();
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    String referenceTarget = "http://reference.niem.gov/niem/specification/"
        + "naming-and-design-rules/5.0/#ReferenceSchemaDocument";
    String unrelatedTarget = "https://example.test/specification/other#SchemaDocument";

    MvcResult response = mockMvc.perform(multipart("/validation/message-specification")
            .file(this.createTargetArchive(referenceTarget + " " + unrelatedTarget)))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andReturn();

    JsonNode report = new ObjectMapper().readTree(response.getResponse().getContentAsString());
    boolean hasEvaluatedNdrTest = false;
    for (JsonNode test : report.get("tests")) {
      if (test.get("id").asText().startsWith("validate-ndr-")
          && "evaluated".equals(test.get("evaluationState").asText())) {
        hasEvaluatedNdrTest = true;
      }
      String reasonCode = test.has("reasonCode") ? test.get("reasonCode").asText() : null;
      assertTrue(!"ndr_conformance_target_invalid".equals(reasonCode), test.toString());
      assertTrue(!"ndr_conformance_target_missing".equals(reasonCode), test.toString());
    }
    assertTrue(hasEvaluatedNdrTest, report.toString());
  }

  /**
   * Creates a report representing a schema whose NDR target cannot be evaluated.
   *
   * @return report with synchronized test and result diagnostics
   */
  private TestReport createInsufficientInformationReport() {
    gov.niem.tools.api.validation.Test test = this.createInsufficientInformationTest();

    TestReport report = new TestReport();
    report.tests.add(test);
    return report;
  }

  /**
   * Creates a test representing a schema whose NDR target cannot be evaluated.
   *
   * @return test with synchronized diagnostic metadata
   */
  private gov.niem.tools.api.validation.Test createInsufficientInformationTest() {
    gov.niem.tools.api.validation.Test test = new gov.niem.tools.api.validation.Test(
        "validate-ndr");
    TestResult result = new TestResult(test.id);
    result.status = TestResult.Status.warning;
    result.message = "NDR conformance target is missing";
    test.results.add(result);
    test.markInsufficientInformation("ndr_conformance_target_missing");
    return test;
  }

  /**
   * Creates a standalone controller with the endpoint dependencies used by these tests.
   *
   * @param niemService mocked NIEM validation service
   * @param validationService report-format service
   * @return configured validation controller
   */
  private ValidationController createHttpController(
      gov.niem.tools.api.validation.niem.NiemValidationService niemService,
      gov.niem.tools.api.validation.base.ValidationService validationService) {
    ValidationController controller = new ValidationController();
    controller.niemValidationService = niemService;
    controller.validationService = validationService;
    controller.xmlValidationService = mock(
        gov.niem.tools.api.validation.xml.XmlValidationService.class);
    return controller;
  }

  /**
   * Creates a standalone controller using the production XML Catalog ZIP validator.
   *
   * @return configured controller for archive catalog route tests
   */
  private ValidationController createXmlCatalogHttpController() {
    ValidationController controller = new ValidationController();
    controller.xmlValidationService = new gov.niem.tools.api.validation.xml.XmlValidationService();
    controller.validationService = new gov.niem.tools.api.validation.base.ValidationService();
    return controller;
  }

  /**
   * Creates a controller whose real NIEM service extracts an archive while validators return
   * deterministic catalog and NDR diagnostics.
   *
   * @return configured controller for archive-backed endpoint tests
   */
  private ValidationController createArchiveHttpController() throws Exception {
    gov.niem.tools.api.validation.xml.XmlValidationService xmlService =
        mock(gov.niem.tools.api.validation.xml.XmlValidationService.class);
    when(xmlService.validateXmlOnly(any(java.io.File.class),
        any(javax.xml.transform.Source[].class), any(String.class), any(String.class)))
        .thenReturn(this.createEvaluatedTest("validate-message-catalog",
            TestResult.Status.passed));
    when(xmlService.validateXsd(any(java.io.File[].class))).thenReturn(
        this.createEvaluatedTest("xsd-validation", TestResult.Status.passed));
    when(xmlService.validateXsd(any(java.io.File[].class), any(java.nio.file.Path.class)))
        .thenReturn(this.createEvaluatedTest("xsd-validation", TestResult.Status.passed));
    when(xmlService.validateXmlCatalogArchive(any(java.io.File.class),
        any(java.nio.file.Path.class)))
        .thenReturn(this.createArchiveCatalogTests());

    gov.niem.tools.api.validation.niem.ndr.NdrValidationService ndrService =
        mock(gov.niem.tools.api.validation.niem.ndr.NdrValidationService.class);
    when(ndrService.validateXsdWithNdr(any(List.class), any(Boolean.class),
        any(java.io.File.class), any(java.nio.file.Path.class))).thenReturn(new LinkedList<>(
            List.of(this.createInsufficientInformationTest())));

    gov.niem.tools.api.validation.niem.NiemValidationService niemService =
        new gov.niem.tools.api.validation.niem.NiemValidationService();
    ReflectionTestUtils.setField(niemService, "xmlValidationService", xmlService);
    ReflectionTestUtils.setField(niemService, "ndrValidationService", ndrService);

    ValidationController controller = new ValidationController();
    controller.niemValidationService = niemService;
    controller.validationService = new gov.niem.tools.api.validation.base.ValidationService();
    controller.xmlValidationService = xmlService;
    return controller;
  }

  /**
   * Creates an archive endpoint controller using the production NDR target classifier.
   *
   * @return configured controller for target metadata tests
   * @throws Exception if validator mocks cannot be configured
   */
  private ValidationController createTargetArchiveHttpController() throws Exception {
    gov.niem.tools.api.validation.xml.XmlValidationService xmlService =
        mock(gov.niem.tools.api.validation.xml.XmlValidationService.class);
    when(xmlService.validateXmlOnly(any(java.io.File.class),
        any(javax.xml.transform.Source[].class), any(String.class), any(String.class)))
        .thenReturn(this.createEvaluatedTest("validate-message-catalog",
            TestResult.Status.passed));
    when(xmlService.validateXsd(any(java.io.File[].class))).thenReturn(
        this.createEvaluatedTest("xsd-validation", TestResult.Status.passed));
    when(xmlService.validateXsd(any(java.io.File[].class), any(java.nio.file.Path.class)))
        .thenReturn(this.createEvaluatedTest("xsd-validation", TestResult.Status.passed));
    when(xmlService.validateXmlCatalogArchive(any(java.io.File.class),
        any(java.nio.file.Path.class))).thenReturn(new LinkedList<>());

    gov.niem.tools.api.validation.niem.NiemValidationService niemService =
        new gov.niem.tools.api.validation.niem.NiemValidationService();
    ReflectionTestUtils.setField(niemService, "xmlValidationService", xmlService);
    ReflectionTestUtils.setField(niemService, "ndrValidationService",
        this.createInitializedNdrService());

    ValidationController controller = new ValidationController();
    controller.niemValidationService = niemService;
    controller.validationService = new gov.niem.tools.api.validation.base.ValidationService();
    controller.xmlValidationService = xmlService;
    return controller;
  }

  /**
   * Initializes the production NDR service for route-level target-selection coverage.
   *
   * @return initialized NDR validation service
   * @throws Exception if bundled stylesheets cannot be loaded
   */
  private gov.niem.tools.api.validation.niem.ndr.NdrValidationService createInitializedNdrService()
      throws Exception {
    gov.niem.tools.api.validation.niem.ndr.NdrValidationService service =
        new gov.niem.tools.api.validation.niem.ndr.NdrValidationService();
    service.init();
    return service;
  }

  /**
   * Creates a small archive with the recognized message catalog, XML Catalog, and XSD inputs.
   *
   * @return multipart archive upload
   * @throws Exception if the archive cannot be created
   */
  private MockMultipartFile createMessageSpecificationArchive() throws Exception {
    return this.createTargetArchive(null);
  }

  /**
   * Creates a catalog ZIP with an optional target schema namespace.
   *
   * @param catalogName catalog namespace mapping
   * @param catalogTarget catalog relative target path
   * @param schemaNamespace optional schema namespace, or null to omit the schema
   * @return multipart XML Catalog ZIP upload
   * @throws Exception if the archive cannot be created
   */
  private MockMultipartFile createXmlCatalogArchive(String catalogName, String catalogTarget,
      String schemaNamespace) throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ZipOutputStream archive = new ZipOutputStream(bytes)) {
      this.addZipEntry(archive, "xml-catalog.xml", "<catalog xmlns=\""
          + "urn:oasis:names:tc:entity:xmlns:xml:catalog\"><uri name=\""
          + catalogName + "\" uri=\"" + catalogTarget + "\"/></catalog>");
      if (schemaNamespace != null) {
        this.addZipEntry(archive, catalogTarget, "<xs:schema xmlns:xs=\""
            + "http://www.w3.org/2001/XMLSchema\" targetNamespace=\""
            + schemaNamespace + "\"/>");
      }
    }
    return new MockMultipartFile("file", "xml-catalog.zip", "application/zip",
        bytes.toByteArray());
  }

  /**
   * Creates a small archive containing a schema with optional NDR target metadata.
   *
   * @param conformanceTargets NDR target declaration, or null to omit the attribute
   * @return multipart archive upload
   * @throws Exception if the archive cannot be created
   */
  private MockMultipartFile createTargetArchive(String conformanceTargets) throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ZipOutputStream archive = new ZipOutputStream(bytes)) {
      this.addZipEntry(archive, "iepd-catalog.xml", "<catalog/>");
      this.addZipEntry(archive, "xml-catalog.xml",
          "<catalog xmlns=\"urn:oasis:names:tc:entity:xmlns:xml:catalog\"/>");
      String targetAttribute = conformanceTargets == null ? "" : " conformanceTargets=\""
          + conformanceTargets + "\"";
      this.addZipEntry(archive, "schema.xsd", "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
          + targetAttribute + " targetNamespace=\"urn:archive-target\"/>");
    }
    return new MockMultipartFile("file", "message-specification.zip", "application/zip",
        bytes.toByteArray());
  }

  /**
   * Adds a UTF-8 text entry to a test ZIP archive.
   *
   * @param archive destination ZIP stream
   * @param name entry path
   * @param content entry content
   * @throws Exception if the entry cannot be written
   */
  private void addZipEntry(ZipOutputStream archive, String name, String content) throws Exception {
    archive.putNextEntry(new ZipEntry(name));
    archive.write(content.getBytes(StandardCharsets.UTF_8));
    archive.closeEntry();
  }

  /**
   * Creates the archive catalog diagnostic returned by the mocked archive validator.
   *
   * @return archive catalog test list
   */
  private List<gov.niem.tools.api.validation.Test> createArchiveCatalogTests() {
    gov.niem.tools.api.validation.Test test = new gov.niem.tools.api.validation.Test(
        "xml_catalog_target_resolution");
    test.status = TestResult.Status.error;
    test.evaluationState = gov.niem.tools.api.validation.Test.EvaluationState.evaluated;
    TestResult result = new TestResult(test.id);
    result.status = TestResult.Status.error;
    result.evaluationState = gov.niem.tools.api.validation.Test.EvaluationState.evaluated;
    result.reasonCode = "xml_catalog_archive_escape";
    result.message = "XML Catalog target escapes the archive.";
    test.results.add(result);
    return new LinkedList<>(List.of(test));
  }

  /**
   * Creates a completed test with one result for mocked archive dependencies.
   *
   * @param id test identifier
   * @param status result status
   * @return evaluated test
   */
  private gov.niem.tools.api.validation.Test createEvaluatedTest(String id,
      TestResult.Status status) {
    gov.niem.tools.api.validation.Test test = new gov.niem.tools.api.validation.Test(id);
    test.status = status;
    test.ran = true;
    test.evaluationState = gov.niem.tools.api.validation.Test.EvaluationState.evaluated;
    TestResult result = new TestResult(id);
    result.status = status;
    result.evaluationState = test.evaluationState;
    test.results.add(result);
    return test;
  }

  /**
   * Finds a report test by identifier.
   *
   * @param report serialized validation report
   * @param id test identifier
   * @return matching test, or null when absent
   */
  private JsonNode findTest(JsonNode report, String id) {
    for (JsonNode test : report.get("tests")) {
      if (id.equals(test.get("id").asText())) {
        return test;
      }
    }
    return null;
  }
}
