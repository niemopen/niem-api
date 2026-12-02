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
