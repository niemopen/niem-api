package gov.niem.tools.api.transform;

import gov.niem.tools.api.core.exceptions.BadRequestException;
import gov.niem.tools.api.core.exceptions.GlobalExceptionHandler;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * Verifies the multipart HTTP contract for model transformations.
 */
public class TransformControllerTest {

  /**
   * Verifies that a successful CMF transformation returns its body, media type, and filename.
   */
  @Test
  public void returnsTransformedCmfWithDownloadMetadata() throws Exception {
    TransformService transformService = mock(TransformService.class);
    when(transformService.getOutputFilename(TransformTo.cmf, "model", "xsd"))
        .thenReturn("model.cmf.xml");
    when(transformService.getOutputMediaType(TransformTo.cmf, "xsd"))
        .thenReturn(MediaType.APPLICATION_XML);
    when(transformService.transform(eq(TransformFrom.xsd), eq(TransformTo.cmf),
        org.mockito.ArgumentMatchers.any()))
        .thenReturn("<Model/>".getBytes(StandardCharsets.UTF_8));

    TransformController controller = new TransformController();
    controller.transformService = transformService;
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();

    MockMultipartFile input = new MockMultipartFile(
        "file", "model.xsd", MediaType.APPLICATION_XML_VALUE, "<schema/>".getBytes());

    mockMvc.perform(multipart("/transforms/models")
            .file(input)
            .param("from", "xsd")
            .param("to", "cmf"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML))
        .andExpect(content().string("<Model/>"))
        .andExpect(header().string("Content-Disposition", containsString("model.cmf.xml")));
  }

  /**
   * Verifies output metadata for RDF, JSON Schema, and both XSD response modes.
   */
  @Test
  public void returnsMetadataForSupportedOutputFormats() throws Exception {
    TransformService transformService = mock(TransformService.class);
    when(transformService.getOutputFilename(TransformTo.rdf, "model", "xsd"))
        .thenReturn("model.ttl");
    when(transformService.getOutputMediaType(TransformTo.rdf, "xsd"))
        .thenReturn(MediaType.TEXT_PLAIN);
    when(transformService.getOutputFilename(TransformTo.json_schema, "model", "xsd"))
        .thenReturn("model.schema.json");
    when(transformService.getOutputMediaType(TransformTo.json_schema, "xsd"))
        .thenReturn(MediaType.APPLICATION_JSON);
    when(transformService.getOutputFilename(TransformTo.xsd, "model", "xsd"))
        .thenReturn("model.xsd");
    when(transformService.getOutputMediaType(TransformTo.xsd, "xsd"))
        .thenReturn(MediaType.APPLICATION_XML);
    when(transformService.getOutputFilename(TransformTo.xsd, "model", "zip"))
        .thenReturn("model.zip");
    when(transformService.getOutputMediaType(TransformTo.xsd, "zip"))
        .thenReturn(MediaType.valueOf("application/zip"));
    when(transformService.transform(eq(TransformFrom.xsd), eq(TransformTo.rdf),
        org.mockito.ArgumentMatchers.any()))
        .thenReturn("@prefix nc: <urn:test:nc#>.".getBytes(StandardCharsets.UTF_8));
    when(transformService.transform(eq(TransformFrom.xsd), eq(TransformTo.json_schema),
        org.mockito.ArgumentMatchers.any()))
        .thenReturn("{\"$schema\":\"test\"}".getBytes(StandardCharsets.UTF_8));
    when(transformService.transform(eq(TransformFrom.xsd), eq(TransformTo.xsd),
        org.mockito.ArgumentMatchers.any()))
        .thenReturn("<xs:schema/>".getBytes(StandardCharsets.UTF_8));

    TransformController controller = new TransformController();
    controller.transformService = transformService;
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();

    MockMultipartFile xsdInput = new MockMultipartFile(
        "file", "model.xsd", MediaType.APPLICATION_XML_VALUE, "<schema/>".getBytes());
    MockMultipartFile zipInput = new MockMultipartFile(
        "file", "model.zip", "application/zip", "ZIP".getBytes());

    mockMvc.perform(multipart("/transforms/models")
            .file(xsdInput)
            .param("from", "xsd")
            .param("to", "rdf"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN))
        .andExpect(header().string("Content-Disposition", containsString("model.ttl")));

    mockMvc.perform(multipart("/transforms/models")
            .file(xsdInput)
            .param("from", "xsd")
            .param("to", "json_schema"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(header().string("Content-Disposition", containsString("model.schema.json")));

    mockMvc.perform(multipart("/transforms/models")
            .file(xsdInput)
            .param("from", "xsd")
            .param("to", "xsd"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML))
        .andExpect(header().string("Content-Disposition", containsString("model.xsd")));

    mockMvc.perform(multipart("/transforms/models")
            .file(zipInput)
            .param("from", "xsd")
            .param("to", "xsd"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.valueOf("application/zip")))
        .andExpect(header().string("Content-Disposition", containsString("model.zip")));
  }

  /**
   * Verifies that the required multipart file is enforced by request binding.
   */
  @Test
  public void rejectsRequestWithoutInputFile() throws Exception {
    TransformController controller = new TransformController();
    controller.transformService = mock(TransformService.class);
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();

    mockMvc.perform(multipart("/transforms/models")
            .param("from", "xsd")
            .param("to", "cmf"))
        .andExpect(status().isBadRequest());
  }

  /**
   * Verifies that the multipart content type is required by request mapping.
   */
  @Test
  public void rejectsUnsupportedRequestContentType() throws Exception {
    TransformController controller = new TransformController();
    controller.transformService = mock(TransformService.class);
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();

    mockMvc.perform(post("/transforms/models")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{}"))
        .andExpect(status().isUnsupportedMediaType());
  }

  /**
   * Verifies that enum conversion rejects unsupported transformation formats.
   */
  @Test
  public void rejectsUnsupportedTransformationFormat() throws Exception {
    TransformController controller = new TransformController();
    controller.transformService = mock(TransformService.class);
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();

    MockMultipartFile input = new MockMultipartFile(
        "file", "model.xsd", MediaType.APPLICATION_XML_VALUE, "<schema/>".getBytes());

    mockMvc.perform(multipart("/transforms/models")
            .file(input)
            .param("from", "unsupported")
            .param("to", "cmf"))
        .andExpect(status().isBadRequest());
  }

  /**
   * Verifies that enum conversion rejects an unsupported output format.
   */
  @Test
  public void rejectsUnsupportedOutputFormat() throws Exception {
    TransformController controller = new TransformController();
    controller.transformService = mock(TransformService.class);
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();

    MockMultipartFile input = new MockMultipartFile(
        "file", "model.xsd", MediaType.APPLICATION_XML_VALUE, "<schema/>".getBytes());

    mockMvc.perform(multipart("/transforms/models")
            .file(input)
            .param("from", "xsd")
            .param("to", "unsupported"))
        .andExpect(status().isBadRequest());
  }

  /**
   * Verifies that the required output format is enforced by request binding.
   */
  @Test
  public void rejectsRequestWithoutOutputFormat() throws Exception {
    TransformController controller = new TransformController();
    controller.transformService = mock(TransformService.class);
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();

    MockMultipartFile input = new MockMultipartFile(
        "file", "model.xsd", MediaType.APPLICATION_XML_VALUE, "<schema/>".getBytes());

    mockMvc.perform(multipart("/transforms/models")
            .file(input)
            .param("from", "xsd"))
        .andExpect(status().isBadRequest());
  }

  /**
   * Verifies that a transform validation failure remains a client error at the HTTP boundary.
   */
  @Test
  public void returnsBadRequestForMalformedInput() throws Exception {
    TransformService transformService = mock(TransformService.class);
    when(transformService.getOutputFilename(TransformTo.cmf, "model", "xsd"))
        .thenReturn("model.cmf.xml");
    when(transformService.getOutputMediaType(TransformTo.cmf, "xsd"))
        .thenReturn(MediaType.APPLICATION_XML);
    when(transformService.transform(eq(TransformFrom.xsd), eq(TransformTo.cmf),
        org.mockito.ArgumentMatchers.any()))
        .thenThrow(new BadRequestException("Malformed model input"));

    TransformController controller = new TransformController();
    controller.transformService = transformService;
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();

    MockMultipartFile input = new MockMultipartFile(
        "file", "model.xsd", MediaType.APPLICATION_XML_VALUE, "not XML".getBytes());

    mockMvc.perform(multipart("/transforms/models")
            .file(input)
            .param("from", "xsd")
            .param("to", "cmf"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(header().string("X-Error-Message", containsString("Malformed model input")))
        .andExpect(header().exists("X-Request-ID"))
        .andExpect(jsonPath("$.status").value(400))
        .andExpect(jsonPath("$.title").value("Bad Request"))
        .andExpect(jsonPath("$.detail").value("Malformed model input"))
        .andExpect(jsonPath("$.instance").value("/transforms/models"))
        .andExpect(jsonPath("$.requestId").isNotEmpty());
  }
}
