
package gov.niem.tools.api.core.utils;

import gov.niem.tools.api.TestUtils;
import gov.niem.tools.api.core.config.Config;
import gov.niem.tools.api.core.exceptions.BadRequestException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.web.multipart.MultipartFile;

/**
 * Verifies safe handling of CMF-tool diagnostics.
 */
public class CmfUtilsTest {

  @Test
  public void extractsDiagnosticsWithAndWithoutFilenameMarkers() {
    String diagnostics = "model.cmf.xml: line 4: invalid namespace\n"
        + "generic parser warning";

    String message = CmfUtils.formatParseFailure(diagnostics);

    assertEquals("CMF file could not be parsed: line 4: invalid namespace; generic parser warning",
        message);
  }

  @Test
  public void returnsSafeFallbackForMissingDiagnostics() {
    assertEquals("CMF file could not be parsed", CmfUtils.formatParseFailure("\n  \n"));
    assertEquals("CMF file could not be parsed", CmfUtils.formatParseFailure(null));
  }

  @Test
  public void boundsDiagnosticOutput() {
    String message = CmfUtils.formatParseFailure("x".repeat(10_000));

    assertTrue(message.length() <= 4_000);
    assertTrue(message.startsWith("CMF file could not be parsed: "));
  }

  @Test
  public void reportsMalformedCmfWithSafeFallback() throws Exception {
    Config.cmfUri = "https://docs.oasis-open.org/niemopen/ns/specification/cmf/1.0/";
    MultipartFile multipartFile = TestUtils.getMultipartFile(
        "validation/niem/cmf/CrashDriver-5.0-invalid.cmf.xml");

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> CmfUtils.loadCmf(multipartFile));

    assertTrue(exception.getMessage().contains("CMF file could not be parsed"));
  }

  @Test
  public void convertsOnlyTheTerminalTypeSuffixForAugmentationNames() {
    assertEquals("PersonAugmentationType", CmfUtils.getAugmentationClassName("PersonType"));
    assertEquals("TypeContainerAugmentationType",
        CmfUtils.getAugmentationClassName("TypeContainerType"));
    assertEquals("Person", CmfUtils.getAugmentationClassName("Person"));
  }

  @Test
  public void preservesAugmentationNamespaceQualification() {
    assertEquals("j:TypeContainerAugmentationType",
        CmfUtils.getAugmentationClassQname("j", "TypeContainerType"));
  }
}
