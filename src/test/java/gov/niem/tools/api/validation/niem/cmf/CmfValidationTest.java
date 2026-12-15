
package gov.niem.tools.api.validation.niem.cmf;

import gov.niem.tools.api.TestUtils;
import gov.niem.tools.api.validation.base.ValidationUtils;
import gov.niem.tools.api.validation.xml.XmlValidationService;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import javax.xml.transform.Source;
import org.junit.jupiter.api.Test;

/**
 * Tests validation of the bundled CMF specification resources.
 */
public class CmfValidationTest {

  /**
   * Validates the bundled CMF 1.0.0 model against its schema resources.
   */
  @Test
  public void checkCmfV1_0_0Validation() throws Exception {
    File cmfFile = TestUtils.getResourcesFile("validation/niem/cmf/v1.0/model.cmf");
    Source[] xsdSources = ValidationUtils.getClasspathXsdSources(
        "validation/niem/cmf/v1.0/model.xsd");

    XmlValidationService xmlValidationService = new XmlValidationService();
    gov.niem.tools.api.validation.Test test =
        xmlValidationService.validateXmlOnly(cmfFile, xsdSources,
        "validate-cmf", "Validate the CMF 1.0.0 model");

    assertEquals(0, test.countErrors());
  }
}
