
package gov.niem.tools.api.validation.web;

import gov.niem.tools.api.validation.TestReport;
import gov.niem.tools.api.validation.TestResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.LinkedList;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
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
}
