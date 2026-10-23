package gov.niem.tools.api.migration;

import gov.niem.tools.api.Application;
import gov.niem.tools.api.TestUtils;
import gov.niem.tools.api.core.config.Config;
import gov.niem.tools.api.core.utils.CmfUtils;
import gov.niem.tools.api.core.utils.FileUtils;
import gov.niem.tools.api.core.utils.ZipUtils;
import gov.niem.tools.api.db.model.Model;
import gov.niem.tools.api.migrate.MigrationService;
import gov.niem.tools.api.transform.TransformFrom;
import gov.niem.tools.api.transform.TransformService;
import gov.niem.tools.api.transform.TransformTo;
import gov.niem.tools.api.validation.xml.XmlValidationService;

import org.mitre.niem.cmf.ClassType;
import org.mitre.niem.cmf.Restriction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Test CMF migrations to more recent versions.
 */
@SpringBootTest(classes = {MigrationService.class, Model.class, Application.class, Config.class,
    TransformService.class})
public class MigrationTest {

  @Autowired
  MigrationService migrationService;

  @Autowired
  TransformService transformService;

  @Autowired
  XmlValidationService xmlValidationService;

  private static final String PATH_CMF = "migration/niem-3.0-subset.cmf.xml";
  private static final String PATH_SUBSET_REGRESSION_XSD_ZIP =
      "transform/Subset-4.2-transform-migration-regression.zip";

  /**
   * Test a single migration pass.
   *
   * @todo Test currently checks to see that the call succeeds. Add more detailed response checking.
   */
  @Test
  @Transactional
  public void checkMigrationSingleIteration() throws Exception {
    MultipartFile multipartFile = TestUtils.getMultipartFile(PATH_CMF);
    @SuppressWarnings("unused")
    byte[] bytes = migrationService.migrateCmf("niem", "model", "3.0", "3.1", multipartFile);
    assertTrue(true);
  }

  /**
   * Test multiple migration passes.
   *
   * @todo Test currently checks to see that the call succeeds. Add more detailed response checking.
   */
  @Test
  @Transactional
  public void checkMigrationMultiIteration() throws Exception {
    MultipartFile multipartFile = TestUtils.getMultipartFile(PATH_CMF);
    @SuppressWarnings("unused")
    byte[] bytes = migrationService.migrateCmf("niem", "model", "3.0", "3.2", multipartFile);
    assertTrue(true);
  }

  /**
   * Check the reduced subset through transform, migration, reverse transform, and validation.
   */
  @Test
  @Transactional(readOnly = true)
  public void checkSubsetRegressionWorkflow() throws Exception {
    MultipartFile xsdFile = TestUtils.getMultipartFile(PATH_SUBSET_REGRESSION_XSD_ZIP);
    byte[] cmfBytes = transformService.transform(TransformFrom.xsd, TransformTo.cmf, xsdFile);
    MultipartFile cmfFile = new MockMultipartFile(
        "file", "Subset-4.2-transform-migration-regression.cmf.xml",
        "application/xml", cmfBytes);

    byte[] migrationBytes = migrationService.migrateCmf(
        "niem", "model", "4.2", "5.2", cmfFile);
    assertTrue(migrationBytes.length > 0);

    File migrationFile = FileUtils.createTempFile("subset-regression", "zip");
    FileUtils.saveFile(migrationFile.toPath(), migrationBytes);
    Path migrationDirectory = ZipUtils.unzip(migrationFile.toPath());
    List<Path> migratedCmfPaths = FileUtils.getFilePathsFromDirWithExtension(migrationDirectory,
        ".cmf.xml");
    Path migratedCmfPath = migratedCmfPaths
        .stream()
        .findFirst()
        .orElseThrow();
    MultipartFile migratedCmfFile = new MockMultipartFile(
        "file", migratedCmfPath.getFileName().toString(), "application/xml",
        Files.readAllBytes(migratedCmfPath));

    org.mitre.niem.cmf.Model migratedModel = CmfUtils.loadCmf(migratedCmfFile);
    assertSimpleContentClass(migratedModel, "nc:TextType",
        "http://www.w3.org/2001/XMLSchema/string", false);
    assertSimpleContentClass(migratedModel, "nc:NumericType",
        "http://www.w3.org/2001/XMLSchema/decimal", false);
    assertSimpleContentClass(migratedModel, "nc:ProperNameTextType",
        "http://www.w3.org/2001/XMLSchema/string", false);
    assertSimpleContentClass(migratedModel, "nc:PersonNameTextType",
        "http://www.w3.org/2001/XMLSchema/string", false);
    assertSimpleContentClass(migratedModel, "nc:QuantityType",
        "http://www.w3.org/2001/XMLSchema/decimal", true);
    assertFacetSet(migratedModel, "nc:LatitudeDegreeSimpleType",
        Set.of("MaxInclusive=90", "MinInclusive=-90"));
    assertFacetSet(migratedModel, "nc:LongitudeDegreeSimpleType",
        Set.of("MaxInclusive=180", "MinInclusive=-180"));

    byte[] xsdBytes = transformService.transform(TransformFrom.cmf, TransformTo.xsd,
        migratedCmfFile);
    assertTrue(xsdBytes.length > 0);

    MultipartFile xsdZipFile = new MockMultipartFile(
        "file", "Subset-4.2-transform-migration-regression-5.2.zip",
        "application/zip", xsdBytes);
    gov.niem.tools.api.validation.Test validation = xmlValidationService.validateXsd(xsdZipFile);
    assertEquals(2, validation.countErrors(), validation.getResults().stream()
        .filter(result -> result.getStatus()
            == gov.niem.tools.api.validation.TestResult.Status.error)
        .map(result -> result.getEntity() + ":" + result.getMessage())
        .toList()
        .toString());
  }

  private void assertSimpleContentClass(org.mitre.niem.cmf.Model model, String qname,
      String literalDatatypeUri, boolean hasAttribute) {
    ClassType classType = model.qnToClassType(qname);
    assertTrue(classType != null && classType.hasSimpleContent());
    assertEquals(qname.substring(qname.indexOf(':') + 1).replace("Type", "Literal"),
        classType.literalDataProperty().name());
    assertEquals(literalDatatypeUri, classType.literalDatatype().outsideURI());
    assertEquals(hasAttribute, classType.propAssocL().stream()
        .anyMatch(association -> association.property().isAttribute()));
  }

  private void assertFacetSet(org.mitre.niem.cmf.Model model, String qname,
      Set<String> expectedFacets) {
    Restriction restriction = model.qnToDatatype(qname).asRestriction();
    Set<String> actualFacets = restriction.facetL().stream()
        .map(facet -> facet.category() + "=" + facet.value())
        .collect(java.util.stream.Collectors.toSet());
    assertEquals(expectedFacets.size(), restriction.facetL().size());
    assertEquals(expectedFacets, actualFacets);
  }

}
