package gov.niem.tools.api.transform;

import gov.niem.tools.api.TestUtils;
import gov.niem.tools.api.core.config.Config;
import gov.niem.tools.api.core.exceptions.BadRequestException;
import gov.niem.tools.api.core.utils.CmfUtils;
import gov.niem.tools.api.core.utils.FileUtils;
import gov.niem.tools.api.core.utils.ZipUtils;
import gov.niem.tools.api.validation.xml.XmlValidationService;

import org.mitre.niem.cmf.ClassType;
import org.mitre.niem.cmf.Model;
import org.mitre.niem.cmf.PropertyAssociation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

/**
 * Tests transforms to or from CMF.
 */
@SpringBootTest(classes = {TransformService.class})
public class TransformTest {

  @Autowired
  TransformService transformService;

  @BeforeAll
  public static void initializeConfiguration() {
    Config.cmfVersion = "1.0.0";
    Config.cmfUri = "https://docs.oasis-open.org/niemopen/ns/specification/cmf/1.0/";
  }

  // Full model files
  private static final String PATH_CRASH_DRIVER_CMF = "transform/CrashDriver-5.0.cmf.xml";
  private static final String PATH_CRASH_DRIVER_JSON = "transform/CrashDriver-5.0.schema.json";
  private static final String PATH_CRASH_DRIVER_RDF = "transform/CrashDriver-5.0.ttl";
  private static final String PATH_CRASH_DRIVER_XSD_ZIP = "transform/CrashDriver-5.0.zip";

  // Single namespace files
  private static final String PATH_CORE_CMF = "transform/niem-core-5.0.cmf.xml";
  private static final String PATH_CORE_XSD = "transform/niem-core-5.0.xsd";
  private static final String PATH_CORE_XSD_OUTPUT = "transform/niem-core-5.0.output.xsd";

  private static final String PATH_SUBSET_REGRESSION_XSD_ZIP =
      "transform/Subset-4.2-transform-migration-regression.zip";

  // Invalid CMF file
  private static final String PATH_CRASH_DRIVER_CMF_INVALID =
      "transform/CrashDriver-5.0-0.6.cmf.xml";

  /**
   * Check that a CMF file for a single namespace can be read in and regenerated
   * in the expected canonical format (e.g., sorted, regular formatting, etc.),
   */
  @Test
  public void checkCmfToCmf_single() throws Exception {
    String expected = TestUtils.getResourcesFileText(PATH_CORE_CMF);
    String actual = getTransformAsString(TransformFrom.cmf, TransformTo.cmf, PATH_CORE_CMF);
    assertEquals(expected, actual);
  }

  /**
   * Check that a CMF file for multiple namespaces can be read in and regenerated
   * in the expected canonical format (e.g., sorted, regular formatting, etc.),
   */
  @Test
  public void checkCmfToCmf_multi() throws Exception {
    String expected = TestUtils.getResourcesFileText(PATH_CRASH_DRIVER_CMF);
    String actual = getTransformAsString(TransformFrom.cmf, TransformTo.cmf, PATH_CRASH_DRIVER_CMF);
    assertEquals(expected, actual);
  }

  /**
   * Check that a single XML Schema file can be converted into the expected CMF.
   */
  @Test
  public void checkXsdToCmf() throws Exception {
    String expected = TestUtils.getResourcesFileText(PATH_CORE_CMF);
    String actual = getTransformAsString(TransformFrom.xsd, TransformTo.cmf, PATH_CORE_XSD);
    assertEquals(expected, actual);
  }

  /**
   * Check that a set of XML Schemas in a zip file can be converted into the expected CMF.
   */
  @Test
  public void checkXsdZipToCmf() throws Exception {
    String expected = TestUtils.getResourcesFileText(PATH_CRASH_DRIVER_CMF);
    String actual = getTransformAsString(TransformFrom.xsd, TransformTo.cmf, PATH_CRASH_DRIVER_XSD_ZIP);
    assertEquals(expected, actual);
  }

  /**
   * Check the reduced subset fixture for duplicate CMF property associations.
   */
  @Test
  public void checkSubsetRegressionXsdZipToCmf() throws Exception {
    byte[] bytes = getTransformAsBytes(TransformFrom.xsd, TransformTo.cmf,
        PATH_SUBSET_REGRESSION_XSD_ZIP);
    MultipartFile cmfFile = new MockMultipartFile(
        "file", "Subset-4.2-transform-migration-regression.cmf.xml",
        "application/xml", bytes);
    Model model = CmfUtils.loadCmf(cmfFile);
    ClassType codeType = model.qnToClassType("nc:CodeType");

    assertNotNull(codeType);
    assertEquals(3, codeType.propAssocL().size());

    Set<String> associationKeys = new HashSet<>();
    for (ClassType classType : model.classTypeL()) {
      for (PropertyAssociation association : classType.propAssocL()) {
        String key = String.join("|", classType.qname(), association.property().uri(),
            association.minOccurs(), association.maxOccurs());
        assertTrue(associationKeys.add(key), "Duplicate association: " + key);
      }
    }
  }

  /**
   * Check that a full model CMF file can be converted to the expected set of
   * XML Schemas in a zip file.
   */
  @Test
  public void checkCmfToXsdZip() throws Exception {
    // Run the CMF to XSD transform with a full model
    byte[] bytes = getTransformAsBytes(TransformFrom.cmf, TransformTo.xsd, PATH_CRASH_DRIVER_CMF);
    saveTransformOutput("CrashDriver-5.0.actual.zip", bytes);

    // Save the results of the transform to a temp file
    File actualZipFile = FileUtils.createTempFile("test-transform", "zip");
    FileUtils.saveFile(actualZipFile.toPath(), bytes);

    // Unzip the results to a temp folder
    Path actualZipDir = FileUtils.createTempDir("zip");
    ZipUtils.unzip(actualZipFile.toPath(), actualZipDir);

    // Unzip the expected output
    String expectedOutputResource = PATH_CRASH_DRIVER_XSD_ZIP;
    URL expectedOutputUrl = TestUtils.getResourcesFileUri(expectedOutputResource);
    Path expectedZipDir = FileUtils.createTempDir("zip");
    ZipUtils.unzip(Paths.get(expectedOutputUrl.toURI()), expectedZipDir);

    assertZipEntriesMatch(actualZipFile, Paths.get(expectedOutputUrl.toURI()));
    assertEquals(1, new XmlValidationService().validateXsdZip(actualZipFile).countPassed());

    // Get the list of XSD file paths from the results and the expected folders
    List<Path> actualPaths = FileUtils.getFilePathsFromDirWithExtension(actualZipDir, "xsd");
    List<Path> expectedPaths = FileUtils.getFilePathsFromDirWithExtension(expectedZipDir, "xsd");

    // Check that the actual and expected results have the same number of XSD files
    assertEquals(expectedPaths.size(), actualPaths.size());

    // Check the the given file matches in each zip
    for (Path actualPath : actualPaths) {
      String expectedPathString = actualPath.toString().replace(actualZipDir.toString(), expectedZipDir.toString());

      Path expectedPath = expectedPaths
          .stream()
          .filter(path -> path.toString().equals(expectedPathString))
          .findFirst()
          .orElse(null);

      assertNotNull(expectedPath);

      String expectedText = FileUtils.getFileText(expectedPath);
      String actualText = FileUtils.getFileText(actualPath);

      assertEquals(expectedText, actualText, "XSD output mismatch: " + expectedPath);
    }

    // Delete temp file and folders
    FileUtils.deleteTempFile(actualZipFile);
    FileUtils.deleteTempDir(actualZipDir);
    FileUtils.deleteTempDir(expectedZipDir);
  }

  /**
   * Check that an XSD input can be transformed back to a matching single XSD file.
   */
  @Test
  public void checkXsdToXsdSingle() throws Exception {
    String expected = TestUtils.getResourcesFileText(PATH_CORE_XSD_OUTPUT);
    byte[] bytes = getTransformAsBytes(TransformFrom.xsd, TransformTo.xsd, PATH_CORE_XSD);
    saveTransformOutput("niem-core-5.0.actual.xsd", bytes);
    String actual = new String(bytes, StandardCharsets.UTF_8);

    assertEquals(expected, actual);
    assertWellFormedXml(bytes);
  }

  /**
   * Verifies that generated and expected archives contain the same safe entry paths.
   */
  private void assertZipEntriesMatch(File actualZipFile, Path expectedZipFile) throws Exception {
    Set<String> actualEntries = getZipEntryNames(actualZipFile.toPath());
    Set<String> expectedEntries = getZipEntryNames(expectedZipFile);

    assertEquals(expectedEntries, actualEntries);
    for (String entry : actualEntries) {
      assertTrue(!entry.startsWith("/") && !entry.contains("\\") && !entry.contains("../"),
          "Unsafe generated ZIP entry: " + entry);
    }
  }

  /**
   * Returns normalized entry names from an archive without extracting its contents.
   */
  private Set<String> getZipEntryNames(Path zipPath) throws Exception {
    Set<String> entries = new TreeSet<>();
    try (ZipFile zipFile = new ZipFile(zipPath.toFile())) {
      zipFile.stream().forEach(entry -> entries.add(entry.getName()));
    }
    return entries;
  }

  /**
   * Parses generated XML with external entity and DTD access disabled.
   */
  private void assertWellFormedXml(byte[] xmlBytes) throws Exception {
    DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
    factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
    factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
    factory.newDocumentBuilder().parse(new ByteArrayInputStream(xmlBytes));
  }

  /**
   * Check that a CMF file can be converted to the expected JSON Schema file.
   */
  @Test
  public void checkCmfToJsonSchema() throws Exception {
    String expected = TestUtils.getResourcesFileText(PATH_CRASH_DRIVER_JSON);
    String actual = getTransformAsString(TransformFrom.cmf, TransformTo.json_schema, PATH_CRASH_DRIVER_CMF);
    ObjectMapper mapper = new ObjectMapper();
    assertEquals(normalizeJson(mapper.readTree(expected)), normalizeJson(mapper.readTree(actual)));
  }

  private Object normalizeJson(JsonNode value) {
    if (value.isObject()) {
      Map<String, Object> normalized = new TreeMap<>();
      value.properties().forEach(entry -> {
        normalized.put(entry.getKey(), normalizeJson(entry.getValue()));
      });
      return normalized;
    }
    if (value.isArray()) {
      List<Object> normalized = new ArrayList<>();
      for (JsonNode item : value) {
        normalized.add(normalizeJson(item));
      }
      normalized.sort(Comparator.comparing(Object::toString));
      return normalized;
    }
    return value;
  }

  /**
   * Check that a CMF file can be converted to the expected RDF file.
   */
  @Test
  public void checkCmfToRdf() throws Exception {
    String expected = TestUtils.getResourcesFileText(PATH_CRASH_DRIVER_RDF);
    String actual = getTransformAsString(TransformFrom.cmf, TransformTo.rdf, PATH_CRASH_DRIVER_CMF);
    assertEquals(expected, actual);
  }

  /**
   * Check that an invalid version of a  CMF file returns a helpful error message.
   */
  @Test
  public void checkInvalidCmf() throws Exception {
    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> getTransformAsString(TransformFrom.cmf,
            TransformTo.cmf, PATH_CRASH_DRIVER_CMF_INVALID));

    assertTrue(exception.getMessage().contains("Only CMF version"));
  }

  /**
   * Verifies that an empty XSD upload is rejected as invalid model input.
   */
  @Test
  public void checkEmptyXsdUpload() {
    MultipartFile input = new MockMultipartFile(
        "file", "model.xsd", "application/xml", new byte[0]);

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> transformService.transform(TransformFrom.xsd, TransformTo.cmf, input));
    assertTrue(exception.getReason().contains("Unable to parse XML schema"));
  }

  /**
   * Verifies that an upload without a usable filename is rejected before loading.
   */
  @Test
  public void checkMissingUploadFilename() {
    MultipartFile input = new MockMultipartFile(
        "file", null, "application/octet-stream", new byte[0]);

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> transformService.transform(TransformFrom.xsd, TransformTo.cmf, input));
    assertTrue(exception.getReason().contains("extension"));
  }

  /**
   * Verifies that an invalid ZIP upload is rejected as invalid client input.
   */
  @Test
  public void checkInvalidZipUpload() {
    MultipartFile input = new MockMultipartFile(
        "file", "models.zip", "application/zip", "not a ZIP archive".getBytes());

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> transformService.transform(TransformFrom.xsd, TransformTo.cmf, input));
    assertTrue(exception.getReason().contains("Unable to parse ZIP archive"));
  }

  /**
   * Verifies that a readable archive without schemas is rejected as invalid model input.
   */
  @Test
  public void checkZipWithoutSchemas() throws Exception {
    ByteArrayOutputStream archive = new ByteArrayOutputStream();
    try (ZipOutputStream zipOutput = new ZipOutputStream(archive)) {
      // Leave the archive valid but empty so schema discovery has no inputs.
    }

    MultipartFile input = new MockMultipartFile(
        "file", "models.zip", "application/zip", archive.toByteArray());

    BadRequestException exception = assertThrows(BadRequestException.class,
        () -> transformService.transform(TransformFrom.xsd, TransformTo.cmf, input));
    assertTrue(exception.getReason().contains("no usable XSD schemas"));
  }

  /**
   * Check if input file extensions are valid based on the given transformation "from" values.
   */
  @Test
  public void checkInputFileExtension() {

    // from "xsd" tests
    fileExtensionShouldPass("xsd", "xsd");
    fileExtensionShouldPass("xsd", "zip");
    fileExtensionShouldPass("xsd", "XSD");
    fileExtensionShouldPass("xsd", "ZIP");

    fileExtensionShouldFail("xsd", "json");
    fileExtensionShouldFail("xsd", "rdf");
    fileExtensionShouldFail("xsd", "cmf");

    // from "cmf" tests
    fileExtensionShouldPass("cmf", "cmf");
    fileExtensionShouldPass("cmf", "cmf.xml");
    fileExtensionShouldPass("cmf", "CMF");
    fileExtensionShouldPass("cmf", "CMF.XML");

    fileExtensionShouldFail("cmf", "xml");
    fileExtensionShouldFail("cmf", "xsd");
    fileExtensionShouldFail("cmf", "txt");
    fileExtensionShouldFail("cmf", "zip");
  }

  /**
   * Verifies that uppercase XSD extensions retain the single-file output contract.
   */
  @Test
  public void checkUppercaseXsdOutputContract() throws Exception {
    assertEquals("model.xsd", transformService.getOutputFilename(TransformTo.xsd, "model", "XSD"));
    assertEquals(org.springframework.http.MediaType.APPLICATION_XML,
        transformService.getOutputMediaType(TransformTo.xsd, "XSD"));
  }

  /**
   * Run the transform and return the results as a byte array, which can be converted
   * to a string or saved as a zip file.
   */
  private byte[] getTransformAsBytes(TransformFrom from, TransformTo to, String inputResourcePath)
      throws Exception {
    MultipartFile inputFile = TestUtils.getMultipartFile(inputResourcePath);
    return transformService.transform(from, to, inputFile);
  }

  /**
   * Run the transform and convert the results to a string.  Can be uses for transforms that
   * return a single text file (as opposed to a zip file).
   */
  private String getTransformAsString(TransformFrom from, TransformTo to, String inputResourcePath)
      throws Exception {
    byte[] bytes = getTransformAsBytes(from, to, inputResourcePath);
    return new String(bytes);
  }

  private void saveTransformOutput(String filename, byte[] bytes) throws Exception {
    Path outputDirectory = Path.of("build/transform-output");
    Files.createDirectories(outputDirectory);
    Files.write(outputDirectory.resolve(filename), bytes);
  }

  /**
   * Calls the testFileExtension helper, with shouldPassTest = true.
   *
   * @param from - Specified format of the model being transformed.
   * @param extension - File extension that should be obtained from the input.
   */
  private void fileExtensionShouldPass(String from, String extension) {
    testFileExtension(from, extension, true);
  }

  /**
   * Calls the testFileExtension helper, with shouldPassTest = false.
   *
   * @param from - Specified format of the model being transformed.
   * @param extension - File extension that should be obtained from the input.
   */
  private void fileExtensionShouldFail(String from, String extension) {
    testFileExtension(from, extension, false);
  }

  /**
   * Test if the file extension is valid based on the given "from" value.
   *
   * @param from - Specified format of the model being transformed.
   * @param extension - File extension that should be obtained from the input.
   * @param shouldPassTest - True if the test is expected to pass; false
   *     if the test is expected to fail.
   */
  private void testFileExtension(String from, String extension, Boolean shouldPassTest) {

    String message = String.format("from %s with file extension %s", from, extension);

    Executable test = () -> TransformService.checkInputFileExtension(
          TransformFrom.valueOf(from), extension);

    if (shouldPassTest) {
      assertDoesNotThrow(test, message + " should pass");
    }
    else {
      assertThrows(BadRequestException.class, test, message + " should fail");
    }

  }

}
