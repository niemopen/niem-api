package gov.niem.tools.api.validation.niem.ndr;

import gov.niem.tools.api.core.utils.FileUtils;
import gov.niem.tools.api.validation.Test;
import gov.niem.tools.api.validation.Test.Severity;
import gov.niem.tools.api.validation.TestResult;
import gov.niem.tools.api.validation.TestResult.Status;
import gov.niem.tools.api.validation.base.ValidationResourcePaths;
import gov.niem.tools.api.validation.base.ValidationUtils;
import gov.niem.tools.api.validation.xml.catalog.XmlCatalogService;

import jakarta.annotation.PostConstruct;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.stream.StreamSource;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathExpressionException;
import lombok.extern.log4j.Log4j2;
import net.sf.saxon.s9api.Processor;
import net.sf.saxon.s9api.QName;
import net.sf.saxon.s9api.SaxonApiException;
import net.sf.saxon.s9api.Serializer;
import net.sf.saxon.s9api.XdmNode;
import net.sf.saxon.s9api.XdmValue;
import net.sf.saxon.s9api.Xslt30Transformer;
import net.sf.saxon.s9api.XsltCompiler;
import net.sf.saxon.s9api.XsltExecutable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * Validates XML Schemas against NDR validation rules.
 */
@Log4j2
@Service
public class NdrValidationService {

  @Autowired
  XmlCatalogService xmlCatalogService = new XmlCatalogService();

  private final Processor processor = new Processor(false);
  private final XsltCompiler compiler = this.processor.newXsltCompiler();

  private volatile Map<String, XsltExecutable> stylesheets = Collections.emptyMap();

  private static final String LEGACY_NDR_TARGET_PREFIX =
      "http://reference.niem.gov/niem/specification/naming-and-design-rules/";
  private static final String NDR_SIX_TARGET_PREFIX =
      "https://docs.oasis-open.org/niemopen/ns/specification/NDR/";
  private static final Pattern NDR_TARGET_PATTERN = Pattern.compile(
      "^(?:" + Pattern.quote(LEGACY_NDR_TARGET_PREFIX) + "|"
          + Pattern.quote(NDR_SIX_TARGET_PREFIX) + ")([^/#\\s]+)/#"
          + "(Reference|Extension|Message|Subset)SchemaDocument$");

  /**
   * Describes the selected NDR rule set or the reason target selection could not proceed.
   *
   * @param key selected stylesheet key, or null when no supported target was found
   * @param reasonCode machine-readable target classification
   * @param message client-facing diagnostic
   * @param comment additional target guidance
   */
  static record NdrTargetSelection(String key, String reasonCode, String message,
      String comment) {

    /**
     * Determines whether this selection identifies a supported NDR rule set.
     *
     * @return true when a stylesheet key was selected
     */
    private boolean isSupported() {
      return this.key != null;
    }
  }

  /**
   * Initializes NDR Schematron XSL rule files after application initialization.
   */
  @PostConstruct
  public void init() {
    try {
      this.initTransformers();
      log.info("NDR validators loaded");
    }
    catch (Exception exception) {
      log.error("NDR validators failed to load", exception);
      throw new IllegalStateException("NDR validators failed to load", exception);
    }
  }

  private String getNdrKey(String version, String target) {
    return String.format("%s-%s", version, target);
  }

  /**
   * Loads NDR Schematron XSL files.
   */
  private void initTransformers() throws IOException, SaxonApiException {
    if (this.stylesheets.isEmpty()) {
      Path tempPath = FileUtils.createTempDir("validation-ndr");
      try {
        ValidationUtils.copyClasspathFiles(tempPath, ValidationResourcePaths.NIEM_NDR);

        Map<String, XsltExecutable> loadedStylesheets = new HashMap<>();
        this.buildTransformer(tempPath, "3.0", "ref", loadedStylesheets);
        this.buildTransformer(tempPath, "3.0", "ext", loadedStylesheets);
        this.buildTransformer(tempPath, "4.0", "ref", loadedStylesheets);
        this.buildTransformer(tempPath, "4.0", "ext", loadedStylesheets);
        this.buildTransformer(tempPath, "5.0", "ref", loadedStylesheets);
        this.buildTransformer(tempPath, "5.0", "ext", loadedStylesheets);
        this.buildTransformer(tempPath, "6.0", "ref", loadedStylesheets);
        this.buildTransformer(tempPath, "6.0", "ext", loadedStylesheets);
        this.buildTransformer(tempPath, "6.0", "sub", loadedStylesheets);
        this.stylesheets = Map.copyOf(loadedStylesheets);
      }
      finally {
        FileUtils.deleteTempDirQuietly(tempPath);
      }
    }
  }

  /**
   * Compiles and loads NDR stylesheets to prepare for validation requests.
   */
  private void buildTransformer(Path tempPath, String version, String target,
      Map<String, XsltExecutable> loadedStylesheets)
      throws IOException, SaxonApiException {

    String ndrKey = this.getNdrKey(version, target);
    String filepathString = String.format("niem-ndr-rules-%s.xsl", ndrKey);
    Path xslPath = tempPath.resolve(filepathString);
    this.ensureNdrResource(tempPath, filepathString);
    this.ensureNdrResource(tempPath, "ndr-functions-" + version + ".xsl");
    File xslFile = xslPath.toFile();

    XsltExecutable stylesheet = this.compiler.compile(xslFile);
    loadedStylesheets.put(ndrKey, stylesheet);
  }

  /**
   * Ensures an NDR stylesheet dependency is available beside the compiled stylesheet.
   */
  private void ensureNdrResource(Path tempPath, String filename) throws IOException {
    Path resourcePath = tempPath.resolve(filename);
    if (Files.isRegularFile(resourcePath)) {
      return;
    }
    ClassPathResource resource = new ClassPathResource(ValidationResourcePaths.NIEM_NDR
        + "/" + filename);
    if (!resource.exists()) {
      throw new IOException("Missing NDR stylesheet resource: " + filename);
    }
    try (java.io.InputStream inputStream = resource.getInputStream()) {
      Files.copy(inputStream, resourcePath);
    }
  }

  /**
   * Classifies the schema-level conformance target and selects its NDR stylesheet key.
   *
   * <p>Unknown, malformed, and recognized-but-unsupported targets are returned as diagnostics
   * instead of being treated as a successful validation with no rule execution. Non-NDR targets
   * may coexist with one supported NDR target because conformance-target attributes can identify
   * more than one specification. Multiple NDR declarations do not: a supported target combined
   * with a malformed or unsupported NDR target is retained as a target diagnostic.
   *
   * @param conformanceTargets whitespace-separated conformance-target URI values
   * @return supported selection or an explicit target diagnostic
   */
  NdrTargetSelection selectNdrTarget(String conformanceTargets) {
    if (conformanceTargets == null || conformanceTargets.isBlank()) {
      return new NdrTargetSelection(null, "ndr_conformance_target_missing",
          "NO NDR CONFORMANCE TARGET FOUND.  UNABLE TO RUN VALIDATION TESTS.",
          "Add an NDR conformance target to identify the rule set applicable to this schema.");
    }

    String unsupportedTarget = null;
    String malformedTarget = null;
    String supportedKey = null;
    String supportedTarget = null;
    for (String targetValue : conformanceTargets.trim().split("\\s+")) {
      Matcher matcher = NDR_TARGET_PATTERN.matcher(targetValue);
      if (matcher.matches()) {
        String version = matcher.group(1);
        String target = matcher.group(2);
        int majorVersion = this.getMajorVersion(version);
        String targetKey = switch (target) {
          case "Reference" -> String.format("%s-ref", version);
          case "Extension" -> String.format("%s-ext", version);
          case "Subset" -> majorVersion >= 6 ? String.format("%s-sub", version) : null;
          case "Message" -> null;
          default -> null;
        };
        if (targetKey == null) {
          unsupportedTarget = targetValue;
        }
        else if (supportedKey == null) {
          supportedKey = targetKey;
          supportedTarget = targetValue;
        }
        else if (!supportedKey.equals(targetKey)) {
          return new NdrTargetSelection(null, "ndr_conformance_target_ambiguous",
              "MULTIPLE NDR CONFORMANCE TARGETS FOUND.  UNABLE TO SELECT ONE RULE SET.",
              "Keep one supported NDR schema conformance target on the schema.");
        }
      }
      else if (targetValue.startsWith(LEGACY_NDR_TARGET_PREFIX)
          || targetValue.startsWith(NDR_SIX_TARGET_PREFIX)) {
        malformedTarget = targetValue;
      }
    }

    if (supportedKey != null && malformedTarget == null && unsupportedTarget == null) {
      return new NdrTargetSelection(supportedKey, null, null, supportedTarget);
    }
    if (malformedTarget != null) {
      String message = supportedKey == null
          ? "NDR CONFORMANCE TARGET IS MALFORMED.  UNABLE TO RUN VALIDATION TESTS."
          : "INCONSISTENT NDR CONFORMANCE TARGETS FOUND.  UNABLE TO RUN VALIDATION TESTS.";
      return new NdrTargetSelection(null, "ndr_conformance_target_invalid", message,
          "Correct the malformed NDR conformance target URI: " + malformedTarget);
    }
    if (unsupportedTarget != null) {
      String message = supportedKey == null
          ? "NDR CONFORMANCE TARGET IS RECOGNIZED BUT NOT SUPPORTED."
          : "INCONSISTENT NDR CONFORMANCE TARGETS FOUND.  UNABLE TO RUN VALIDATION TESTS.";
      return new NdrTargetSelection(null, "ndr_conformance_target_unsupported", message,
          "The supplied NDR target is not associated with a bundled rule set: "
              + unsupportedTarget);
    }
    return new NdrTargetSelection(null, "ndr_conformance_target_unknown",
        "NDR CONFORMANCE TARGET IS UNKNOWN.  UNABLE TO RUN VALIDATION TESTS.",
        "Use a supported NDR conformance target URI to identify the applicable rule set.");
  }

  /**
   * Extracts the major version from a recognized NDR target version.
   *
   * @param version version component from a target URI
   * @return parsed major version, or zero when it is not numeric
   */
  private int getMajorVersion(String version) {
    String majorVersion = version.contains(".")
        ? version.substring(0, version.indexOf('.')) : version;
    try {
      return Integer.parseInt(majorVersion);
    }
    catch (NumberFormatException exception) {
      return 0;
    }
  }

  private void skipTest(List<Test> tests, Test test, File file, Severity severity,
      Status status, String entityCategory, String message, String comment) {
    this.skipTest(tests, test, file, severity, status, entityCategory, message, comment,
        null);
  }

  /**
   * Records a schema check that was not evaluated with an explicit diagnostic reason.
   */
  private void skipTest(List<Test> tests, Test test, File file, Severity severity,
      Status status, String entityCategory, String message, String comment, String reasonCode) {
    log.info(String.format("%s - %s", file.getName(), message));
    TestResult result = new TestResult(test.id);
    result.status = status;
    result.message = message;
    result.comment = comment == null ? "" : comment;
    result.location = file.getName();
    result.entityCategory = entityCategory;
    test.results.add(result);
    test.category = "validation";
    test.severity = severity;
    test.status = status;
    test.comments = message;
    String effectiveReasonCode = reasonCode == null ? message.contains("UNABLE TO RUN")
        || message.startsWith("No target namespace")
        ? "ndr_conformance_target_unavailable" : "ndr_policy_not_applicable" : reasonCode;
    if (!"ndr_policy_not_applicable".equals(effectiveReasonCode)) {
      test.markInsufficientInformation(effectiveReasonCode);
    }
    else {
      test.markNotApplicable(effectiveReasonCode);
    }
    result.evaluationState = test.evaluationState;
    result.reasonCode = test.reasonCode;
    tests.add(test);
  }

  /**
   * Validate the given files against NDR rules.
   *
   * @param skipNiem - True to skip validation on files with target namespaces
   *     from the NIEM reference model.
   */
  public List<Test> validateXsdWithNdr(List<File> files, Boolean skipNiem) throws Exception {
    return this.validateXsdWithNdr(files, skipNiem, null);
  }

  /**
   * Validates schemas against NDR rules using a supplied or generated XML Catalog.
   *
   * @param files schemas to validate
   * @param skipNiem whether reserved NIEM schemas are skipped
   * @param suppliedCatalog optional archive XML Catalog
   * @return NDR validation tests
   * @throws Exception when catalog preparation or validation fails
   */
  public List<Test> validateXsdWithNdr(List<File> files, Boolean skipNiem, File suppliedCatalog)
      throws Exception {

    List<Test> tests = new LinkedList<>();

    if (skipNiem == null) {
      skipNiem = true;
    }

    XPath xpath = ValidationUtils.getXpath();

    List<File> xsdFiles = files.stream()
        .filter(file -> file.getName().toLowerCase(Locale.ROOT).endsWith(".xsd")).toList();

    File effectiveCatalog = suppliedCatalog;
    boolean generatedCatalog = false;
    if (effectiveCatalog == null) {
      effectiveCatalog = this.xmlCatalogService.generateTemporary(xsdFiles);
      generatedCatalog = true;
    }
    else {
      effectiveCatalog = this.xmlCatalogService.generateEffective(effectiveCatalog, xsdFiles);
      generatedCatalog = true;
    }

    try {
      return this.evaluateNdrFiles(xsdFiles, skipNiem, xpath, effectiveCatalog, tests);
    }
    finally {
      if (generatedCatalog && effectiveCatalog != null) {
        try {
          Files.deleteIfExists(effectiveCatalog.toPath());
        }
        catch (IOException exception) {
          log.warn("Unable to delete generated NDR XML Catalog {}", effectiveCatalog, exception);
        }
      }
    }
  }

  /**
   * Evaluates each schema against its selected NDR stylesheet.
   */
  private List<Test> evaluateNdrFiles(List<File> xsdFiles, Boolean skipNiem, XPath xpath,
      File effectiveCatalog, List<Test> tests) throws Exception {
    for (File file : xsdFiles) {
      Test test = new Test("validate-ndr",
          "Validate NIEM XML schemas against NDR conformance rules");
      test.startTest();
      test.results = new LinkedList<>();

      Document document;
      try {
        document = ValidationUtils.getDocument(file);
      }
      catch (ParserConfigurationException | SAXException | IOException exception) {
        this.failTest(tests, test, file, exception);
        continue;
      }

      String targetNamespace = ValidationUtils.getXsdRootAttributeValue(document,
          xpath, "targetNamespace");

      if (file.getName().endsWith("structures.xsd")
          || file.getName().endsWith("code-lists-instance.xsd")
          || file.getName().endsWith("code-lists-schema-appinfo.xsd")
          || file.getName().endsWith("conformanceTargets.xsd")
          || file.getName().endsWith("appinfo.xsd")) {
        String message = "Skipped validation on NIEM utility schema.";
        this.skipTest(tests, test, file, Severity.info, Status.info, "utility", message, null);
        continue;
      }

      if (targetNamespace == null) {
        String message = "No target namespace found.  This attribute is required for NIEM conformant schemas.";
        String comment = "This warning can be ignored for external standards that are properly handled via NIEM adapter types";
        this.skipTest(tests, test, file, Severity.warning, Status.warning, null, message, comment);
        continue;
      }

      if (skipNiem == true && targetNamespace.startsWith("http://release.niem.gov/niem/")) {
        String message = "Skipped validation on schema with a reserved NIEM uri ('http://release.niem.gov/niem/').";
        this.skipTest(tests, test, file, Severity.info, Status.info, null, message, null);
        continue;
      }

      String conformanceTargets = ValidationUtils.getXsdRootAttributeValue(document,
          xpath, "conformanceTargets");
      NdrTargetSelection selection = this.selectNdrTarget(conformanceTargets);

      if (!selection.isSupported()) {
        this.skipTest(tests, test, file, Severity.warning, Status.warning,
            "ndr target", selection.message(), selection.comment(), selection.reasonCode());
        continue;
      }
      String ndrKey = selection.key();
      XsltExecutable stylesheet = this.stylesheets.get(ndrKey);
      if (stylesheet == null) {
        String message = "NDR CONFORMANCE TARGET HAS NO BUNDLED RULE SET.  UNABLE TO RUN "
            + "VALIDATION TESTS.";
        String comment = "No bundled stylesheet is available for target " + selection.comment();
        this.skipTest(tests, test, file, Severity.warning, Status.warning,
            "ndr target", message, comment, "ndr_rule_set_unavailable");
        continue;
      }

      CatalogDependency dependency = this.findUnavailableCatalogDependency(file, effectiveCatalog);
      if (dependency != null) {
        IOException exception = new IOException(dependency.message());
        if ("xml_catalog_external_target".equals(dependency.reasonCode())) {
          this.blockCatalogEvaluation(tests, test, file, exception);
        }
        else {
          this.deferCatalogEvaluation(tests, test, file, exception);
        }
        continue;
      }

      File tempResultsFiles = FileUtils.createTempFile("validation-ndr", "xml");
      try {
        Xslt30Transformer transformer = stylesheet.load30();
        transformer.setStylesheetParameters(this.catalogParameter(effectiveCatalog));
        // Serializer out = this.processor.newSerializer(new File(file.getName() + "-results.xml"));
        Serializer out = this.processor.newSerializer(tempResultsFiles);
        out.setOutputProperty(Serializer.Property.METHOD, "xml");
        out.setOutputProperty(Serializer.Property.INDENT, "yes");
        transformer.transform(new StreamSource(file), out);

        List<Test> ndrResults = this.processResults(tempResultsFiles,
            file.getName(), ndrKey, document, xpath);
        tests.addAll(ndrResults);
      }
      catch (Exception exception) {
        if (this.isBlockedCatalogResource(exception)) {
          this.blockCatalogEvaluation(tests, test, file, exception);
        }
        else if (this.isUnavailableCatalogResource(exception)) {
          this.deferCatalogEvaluation(tests, test, file, exception);
        }
        else {
          this.failTest(tests, test, file,
              "Unable to run NDR validation for schema.", exception);
        }
      }
      finally {
        FileUtils.deleteTempFileQuietly(tempResultsFiles.toPath());
      }
    }
    return tests;
  }

  /**
   * Builds the Saxon stylesheet parameter containing the catalog document node.
   */
  private Map<QName, XdmValue> catalogParameter(File catalogFile) throws SaxonApiException {
    XdmNode catalog = this.processor.newDocumentBuilder().build(new StreamSource(catalogFile));
    Map<QName, XdmValue> parameters = new LinkedHashMap<>();
    parameters.put(new QName("xml-catalog"), catalog);
    return parameters;
  }

  /**
   * Records an NDR check that could not resolve an optional catalog dependency.
   */
  private void deferCatalogEvaluation(List<Test> tests, Test test, File file,
      Exception exception) {
    this.recordUnavailableCatalogEvaluation(tests, test, file, exception,
        "xml_catalog_unresolved_namespace",
        "NDR validation was not evaluated because an XML Catalog dependency was unavailable.");
  }

  /**
   * Records an NDR check prevented by an external or unsafe catalog resource.
   */
  private void blockCatalogEvaluation(List<Test> tests, Test test, File file,
      Exception exception) {
    this.recordUnavailableCatalogEvaluation(tests, test, file, exception,
        "xml_catalog_external_target",
        "NDR validation was blocked because an XML Catalog resource was not allowed.");
    test.markBlocked(test.reasonCode);
    tests.remove(test);
    tests.add(test);
  }

  /**
   * Adds an unset result for a catalog-dependent check that did not run.
   */
  private void recordUnavailableCatalogEvaluation(List<Test> tests, Test test, File file,
      Exception exception, String reasonCode, String message) {
    TestResult result = new TestResult(test.id);
    result.status = Status.unset;
    result.message = message;
    result.comment = exception.getLocalizedMessage() == null
        ? "" : exception.getLocalizedMessage();
    result.location = file.getName();
    test.category = "validation";
    test.severity = Severity.info;
    test.status = Status.unset;
    test.comments = message;
    test.results.add(result);
    test.markInsufficientInformation(reasonCode);
    tests.add(test);
  }

  /**
   * Identifies evaluator errors caused by a forbidden catalog resource.
   */
  private boolean isBlockedCatalogResource(Exception exception) {
    String message = this.exceptionMessage(exception);
    return message.contains("external") || message.contains("archive_escape")
        || message.contains("access denied") || message.contains("not allowed")
        || message.contains("disallowed");
  }

  /**
   * Identifies evaluator errors caused by an unavailable catalog dependency.
   */
  private boolean isUnavailableCatalogResource(Exception exception) {
    String message = this.exceptionMessage(exception);
    return message.contains("xml-catalog-not-set") || message.contains("xml catalog")
        && (message.contains("resolve") || message.contains("missing")
            || message.contains("cannot find") || message.contains("not found"));
  }

  /**
   * Finds an imported namespace whose effective catalog mapping is unavailable to NDR evaluation.
   *
   * <p>The NDR stylesheets use {@code doc-available()} for catalog lookups. Saxon reports that
   * condition through an XSLT message rather than an exception, so this dependency check runs
   * before stylesheet transformation to preserve the unevaluated-result contract.
   *
   * @param schema schema whose imported namespaces are required
   * @param catalog effective catalog supplied to the stylesheet
   * @return unavailable dependency diagnostic, or null when imports are resolvable
   * @throws Exception when the schema or catalog cannot be inspected
   */
  private CatalogDependency findUnavailableCatalogDependency(File schema, File catalog)
      throws Exception {
    Document schemaDocument = ValidationUtils.getDocument(schema);
    NodeList imports = schemaDocument.getElementsByTagNameNS(
        "http://www.w3.org/2001/XMLSchema", "import");
    Map<String, String> mappings = new LinkedHashMap<>();
    this.collectCatalogMappings(catalog.toPath().toAbsolutePath().normalize(), new HashSet<>(),
        mappings);

    for (int index = 0; index < imports.getLength(); index++) {
      Element importElement = (Element) imports.item(index);
      String namespace = importElement.getAttribute("namespace");
      if (namespace == null || namespace.isBlank()) {
        continue;
      }
      String location = mappings.get(namespace);
      if (location == null || location.isBlank()) {
        return new CatalogDependency("xml_catalog_unresolved_namespace",
            "XML Catalog has no usable mapping for imported namespace " + namespace + ".");
      }
      URI targetUri;
      try {
        targetUri = URI.create(location);
      }
      catch (IllegalArgumentException exception) {
        return new CatalogDependency("xml_catalog_unresolved_namespace",
            "XML Catalog mapping for imported namespace " + namespace + " is invalid.");
      }
      if (targetUri.isAbsolute() || location.startsWith("/")) {
        return new CatalogDependency("xml_catalog_external_target",
            "XML Catalog mapping for imported namespace " + namespace
                + " targets an external resource.");
      }
      Path target = catalog.toPath().toAbsolutePath().normalize().getParent()
          .resolve(location.replace('\\', '/')).normalize();
      if (!Files.isRegularFile(target)) {
        return new CatalogDependency("xml_catalog_unresolved_namespace",
            "XML Catalog mapping for imported namespace " + namespace
                + " does not resolve to a local resource.");
      }
    }
    return null;
  }

  /**
   * Collects URI mappings from an effective catalog and safe local nextCatalog documents.
   *
   * @param catalog catalog file to inspect
   * @param visited catalog paths already inspected
   * @param mappings namespace-to-resource mappings being accumulated
   * @throws Exception when a catalog cannot be securely parsed
   */
  private void collectCatalogMappings(Path catalog, java.util.Set<Path> visited,
      Map<String, String> mappings) throws Exception {
    Path normalizedCatalog = catalog.toAbsolutePath().normalize();
    if (!visited.add(normalizedCatalog) || !Files.isRegularFile(normalizedCatalog)) {
      return;
    }
    Document document = ValidationUtils.getSecureCatalogDocument(normalizedCatalog.toFile());
    NodeList uriNodes = document.getElementsByTagNameNS(
        "urn:oasis:names:tc:entity:xmlns:xml:catalog", "uri");
    for (int index = 0; index < uriNodes.getLength(); index++) {
      Element uri = (Element) uriNodes.item(index);
      String name = uri.getAttribute("name");
      if (!name.isBlank()) {
        mappings.putIfAbsent(name, uri.getAttribute("uri"));
      }
    }
    NodeList nextNodes = document.getElementsByTagNameNS(
        "urn:oasis:names:tc:entity:xmlns:xml:catalog", "nextCatalog");
    for (int index = 0; index < nextNodes.getLength(); index++) {
      Element next = (Element) nextNodes.item(index);
      String location = next.getAttribute("catalog");
      URI uri;
      try {
        uri = URI.create(location);
      }
      catch (IllegalArgumentException exception) {
        continue;
      }
      if (uri.isAbsolute() || location.startsWith("/")) {
        continue;
      }
      Path nextCatalog = normalizedCatalog.getParent()
          .resolve(location.replace('\\', '/')).normalize();
      this.collectCatalogMappings(nextCatalog, visited, mappings);
    }
  }

  /**
   * Describes a catalog dependency that prevents reliable NDR evaluation.
   */
  private record CatalogDependency(String reasonCode, String message) {
  }

  /**
   * Returns a normalized message from an exception chain.
   */
  private String exceptionMessage(Exception exception) {
    StringBuilder message = new StringBuilder();
    Throwable current = exception;
    while (current != null) {
      if (current.getMessage() != null) {
        message.append(' ').append(current.getMessage());
      }
      current = current.getCause();
    }
    return message.toString().toLowerCase(Locale.ROOT);
  }

  /**
   * Records a schema parsing failure without aborting NDR validation for the remaining files.
   *
   * @param tests validation tests being accumulated
   * @param test test associated with the schema
   * @param file schema that could not be parsed
   * @param exception parsing failure to expose as a diagnostic
   */
  private void failTest(List<Test> tests, Test test, File file, Exception exception) {
    this.failTest(tests, test, file, "Unable to parse XML schema for NDR validation.", exception);
  }

  /**
   * Records an NDR processing failure without aborting validation for the remaining files.
   *
   * @param tests validation tests being accumulated
   * @param test test associated with the schema
   * @param file schema that could not be processed
   * @param message bounded client-facing failure message
   * @param exception processing failure to expose as a diagnostic
   */
  private void failTest(List<Test> tests, Test test, File file, String message,
      Exception exception) {
    TestResult result = new TestResult(test.id);
    result.status = Status.error;
    result.message = message;
    result.comment = exception.getLocalizedMessage() == null
        ? "" : exception.getLocalizedMessage();
    result.location = file.getName();
    test.category = "validation";
    test.severity = Severity.error;
    test.status = Status.error;
    test.comments = message;
    test.results.add(result);
    test.endTest();
    test.markExecutionError("ndr_evaluator_error");
    result.evaluationState = test.evaluationState;
    result.reasonCode = test.reasonCode;
    tests.add(test);
  }

  /**
   * Convert results in a SVRL format into a validation report.
   */
  private List<Test> processResults(File file, String filename, String ndrKey,
      Document document, XPath xpath) throws IOException, XPathExpressionException {

    List<Test> tests = new LinkedList<>();

    try (BufferedReader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
      String line = reader.readLine();

      while (line != null) {
        if (!this.isSvrlElement(line, "active-pattern")) {
          line = reader.readLine();
          continue;
        }

        // Rule ID
        line = this.readRequiredLine(reader, "rule identifier");

        if (line.contains("line=")) {
          line = this.readRequiredLine(reader, "rule identifier");
        }

        String ruleId = this.getRequiredAttribute(line, "id", "rule identifier");

        // Rule title
        line = this.readRequiredLine(reader, "rule title");
        final String ruleTitle = this.getRequiredAttribute(line, "name", "rule title");

        Test test = new Test("validate-ndr-" + ruleId);
        test.startTest();

        test.ruleNumber = ruleId;
        test.ruleUrl = this.getRuleUrl(ndrKey, ruleId);
        test.results = new LinkedList<>();
        test.ran = true;
        test.evaluationState = Test.EvaluationState.evaluated;
        test.description = ruleTitle;
        test.notes = String.format("Validated %s with NDR %s rules", filename, ndrKey);

        // Results
        line = reader.readLine();

        while (line != null && !this.isSvrlElement(line, "active-pattern")) {

          TestResult result = new TestResult(test.id);
          result.location = filename;
          result.entity = "";
          result.entityCategory = "";
          result.comment = "";

          String expression = "";

          if (this.isSvrlElement(line, "failed-assert")) {
            // Report error
            result.status = Status.error;
            test.severity = Severity.error;

            line = this.readRequiredLine(reader, "failed assertion location");
            expression = line;

            line = this.readRequiredLine(reader, "failed assertion message");
            String message = line;

            result.message = this.extractSvrlText(message);
            result.comment = "";
            test.results.add(result);
            this.getLocation(result, expression, document, xpath);
          }
          else if (this.isSvrlElement(line, "successful-report")) {
            // Report warning
            line = this.readRequiredLine(reader, "successful report role");
            // String role = line;

            // Get xpath to component
            line = this.readRequiredLine(reader, "successful report location");
            expression = line;

            // Get rule description
            final String comment = this.readRequiredLine(reader, "successful report message");

            result.status = Status.warning;
            test.severity = Severity.warning;
            result.message = "";
            result.comment = this.extractSvrlText(comment);
            test.results.add(result);
            this.getLocation(result, expression, document, xpath);
          }

          line = reader.readLine();
        }

        if (test.results.isEmpty()) {
          NdrValidationService.addPassedResult(test, filename);
        }
        else {
          NdrValidationService.updateTestMetadata(test);
        }

        test.endTest();

        // if (test.countErrors() > 0 || test.countWarnings() > 0) {
        tests.add(test);
        // }
      }
    }

    Collections.sort(tests, Comparator.comparing(Test::getId));

    return tests;
  }

  /**
   * Reads one required line from a generated SVRL document.
   *
   * @param reader SVRL reader
   * @param description expected content description
   * @return next line
   * @throws IOException when the generated result is truncated
   */
  private String readRequiredLine(BufferedReader reader, String description) throws IOException {
    String line = reader.readLine();
    if (line == null) {
      throw new IOException("Malformed SVRL output: missing " + description);
    }
    return line;
  }

  /**
   * Checks whether a serialized SVRL line starts with the requested opening element.
   *
   * @param line serialized SVRL line
   * @param element local SVRL element name
   * @return true when the line contains the requested opening element
   */
  private boolean isSvrlElement(String line, String element) {
    if (line == null) {
      return false;
    }
    String prefix = "<svrl:" + element;
    String trimmed = line.trim();
    if (!trimmed.startsWith(prefix)) {
      return false;
    }
    if (trimmed.length() == prefix.length()) {
      return true;
    }
    char nextCharacter = trimmed.charAt(prefix.length());
    return Character.isWhitespace(nextCharacter) || nextCharacter == '>'
        || nextCharacter == '/';
  }

  /**
   * Extracts a required attribute from one generated SVRL line.
   *
   * @param line SVRL line containing the attribute
   * @param attribute attribute name
   * @param description expected content description
   * @return attribute value
   * @throws IOException when the attribute is absent
   */
  private String getRequiredAttribute(String line, String attribute, String description)
      throws IOException {
    Pattern pattern = Pattern.compile("\\b" + Pattern.quote(attribute) + "=\"([^\"]*)\"");
    Matcher matcher = pattern.matcher(line);
    if (!matcher.find()) {
      throw new IOException("Malformed SVRL output: missing " + description);
    }
    return matcher.group(1);
  }

  /**
   * Adds the standard successful result for an NDR rule with no findings.
   *
   * @param test rule test that completed without findings
   * @param filename schema filename used as the result location
   */
  static void addPassedResult(Test test, String filename) {
    if (test.results == null) {
      test.results = new LinkedList<>();
    }
    TestResult result = new TestResult(test.id);
    result.status = Status.passed;
    result.location = filename;
    result.entity = "";
    result.entityCategory = "";
    result.message = "";
    result.comment = "";
    test.results.add(result);
    test.status = Status.passed;
    test.severity = Severity.info;
    test.comments = "Validation succeeded";
    test.ran = true;
    test.evaluationState = Test.EvaluationState.evaluated;
    result.evaluationState = test.evaluationState;
  }

  /**
   * Synchronizes rule-test status and severity with the strongest result it contains.
   *
   * @param test NDR rule test whose result metadata has been populated
   */
  static void updateTestMetadata(Test test) {
    Status strongestStatus = Status.unset;
    if (test.results != null) {
      for (TestResult result : test.results) {
        if (result != null && statusRank(result.status) > statusRank(strongestStatus)) {
          strongestStatus = result.status;
        }
      }
    }

    test.status = strongestStatus;
    test.severity = switch (strongestStatus) {
      case error -> Severity.error;
      case warning -> Severity.warning;
      default -> Severity.info;
    };
    test.comments = switch (strongestStatus) {
      case error -> "Validation failed";
      case warning -> "Validation encountered warnings";
      case passed -> "Validation succeeded";
      default -> "";
    };
  }

  /**
   * Returns the precedence of a result status when rule findings are combined.
   *
   * @param status result status
   * @return precedence value, with errors ranked highest
   */
  private static int statusRank(Status status) {
    if (status == null) {
      return 0;
    }
    return switch (status) {
      case error -> 4;
      case warning -> 3;
      case info -> 2;
      case passed -> 1;
      case unset -> 0;
    };
  }

  private String getRuleUrl(String ndrKey, String ruleId) {
    String version = ndrKey.substring(0, 3);
    switch (version) {
      case "3.0":
        return "https://reference.niem.gov/niem/specification/naming-and-design-rules/3.0/niem-ndr-3.0.html#" + ruleId;
      case "4.0":
        return "https://reference.niem.gov/niem/specification/naming-and-design-rules/4.0/niem-ndr-4.0.html#" + ruleId;
      case "5.0":
        return "https://reference.niem.gov/niem/specification/naming-and-design-rules/5.0/niem-ndr-5.0.html#" + ruleId;
      case "6.0":
        return "https://niemopen.github.io/niem-naming-design-rules/ndr-v6.0-ps01.html#" + ruleId;
      default:
        return "";
    }
  }

  /**
   * Removes an SVRL text wrapper while preserving the finding text itself.
   *
   * @param line serialized SVRL text element
   * @return text content without formatter whitespace or SVRL markup
   */
  private String extractSvrlText(String line) {
    String text = line.replaceFirst("^\\s*<svrl:text(?:\\s[^>]*)?>", "");
    return text.replaceFirst("</svrl:text>\\s*$", "");
  }

  private void getLocation(TestResult result, String location, Document document, XPath xpath)
      throws XPathExpressionException {

    String expression = location
        .replaceFirst("^ *location=\"", "")
        .replace("\">", "");

    // TODO: Fix URI awareness
    expression = expression
        // NDR-5.0-Schematron-style expression fix
        .replaceAll(" and namespace-uri\\(\\)='http:\\/\\/www.w3.org\\/2001\\/XMLSchema'", "")

        // NDR-6.0-Schematron-style expression fix
        .replaceAll("\\[namespace-uri\\(\\)='http:\\/\\/www.w3.org\\/2001\\/XMLSchema", "")
        .replaceAll("\\*:", "*[local-name()='");

    log.debug("Input file: " + result.location);
    log.debug("Schematron location: " + location.trim());
    log.debug("Modified xpath expression: " + expression);

    Node node = null;

    try {
      node = ValidationUtils.getXpathResult(document, xpath, expression);
    }
    catch (Exception exception) {
      log.error(exception.getMessage());
    }

    if (node != null) {
      result.entityCategory = node.getNodeName();
      log.info(result.entityCategory);

      if (result.entityCategory.equals("xs:documentation")) {
        Node parent = node.getParentNode();
        Node component = parent == null ? null : parent.getParentNode();
        if (component != null) {
          node = component;
          result.entityCategory = node.getNodeName();
        }
      }

      String nodeLabel = this.getNodeLabel(node);
      result.entity = nodeLabel == null ? "" : nodeLabel;

      log.info(result.entityCategory + " - " + result.entity);

    }
  }

  /**
   * Gets the value of the attribute with the given attribute name from the given node,
   * or walks up the node parent hierarchy until it reaches such a node.  Returns
   * null if not found.
   */
  private String getNodeLabel(Node node) {

    if (node == null) {
      return null;
    }

    NamedNodeMap nodeMap = node.getAttributes();

    if (nodeMap == null) {
      return null;
    }

    // Look for attribute "name"
    Node attributeNode = nodeMap.getNamedItem("name");

    if (attributeNode == null) {
      // Look for attribute "value", e.g., `<xs:enumeration value="ABC">
      attributeNode = nodeMap.getNamedItem("value");
    }

    if (attributeNode == null) {
      // Recurse on parent node
      return this.getNodeLabel(node.getParentNode());
    }

    return attributeNode.getNodeValue();

  }

}
