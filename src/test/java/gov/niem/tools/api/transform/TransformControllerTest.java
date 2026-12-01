package gov.niem.tools.api.transform;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller).build();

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
    MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller).build();

    mockMvc.perform(multipart("/transforms/models")
            .param("from", "xsd")
            .param("to", "cmf"))
        .andExpect(status().isBadRequest());
  }
}
