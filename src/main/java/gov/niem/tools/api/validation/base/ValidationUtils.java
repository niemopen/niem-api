package gov.niem.tools.api.validation.base;

import gov.niem.tools.api.core.exceptions.BadRequestException;
import gov.niem.tools.api.core.utils.FileUtils;
import gov.niem.tools.api.validation.xml.XmlValidationUtils;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.transform.Source;
import javax.xml.transform.sax.SAXSource;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.SchemaFactory;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpressionException;
import javax.xml.xpath.XPathFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.util.xml.SimpleNamespaceContext;
import org.springframework.web.multipart.MultipartFile;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.ls.LSException;
import org.w3c.dom.ls.LSResourceResolver;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;

/**
 * Utility functions supporting validation.
 */
public class ValidationUtils {

  /** XML Schema namespace URI. */
  public static final String XML_SCHEMA_NAMESPACE = "http://www.w3.org/2001/XMLSchema";

  /** NIEM 3-5 conformance-target attribute namespace URI. */
  public static final String NIEM_CONFORMANCE_TARGETS_NAMESPACE_3 =
      "http://release.niem.gov/niem/conformanceTargets/3.0/";

  /** NIEM 6 conformance-target attribute namespace URI. */
  public static final String NIEM_CONFORMANCE_TARGETS_NAMESPACE_6 =
      "https://docs.oasis-open.org/niemopen/ns/specification/conformanceTargets/6.0/";

  public static final String TEMP_DIR_BASE = "niem-api-tmp-";
  public static final String TEMP_DIR_PREFIX = "validation-zips";

  public static Path createTempFolder() throws IOException {
    return FileUtils.createTempDir(XmlValidationUtils.TEMP_DIR_PREFIX);
  }

  /**
   * Rejects a missing or empty multipart upload before a parser or archive reader is invoked.
   *
   * @param multipartFile uploaded file to inspect
   * @throws BadRequestException when no content was uploaded
   */
  public static void requireNonEmptyUpload(MultipartFile multipartFile)
      throws BadRequestException {
    if (multipartFile == null || multipartFile.isEmpty() || multipartFile.getSize() == 0) {
      throw new BadRequestException("Uploaded file must not be empty.");
    }
  }

  /**
   * Saves the file in the resources directory with the given class path to
   * the given temporary path and returns the file.
   */
  public static File convertClassPathResourceToFile(Path tempPath, String classPath,
      String filename) throws IOException {
    ClassPathResource resource = new ClassPathResource(classPath);
    File file = FileUtils.file(tempPath + "/" + filename);
    FileUtils.saveFile(file.toPath(), resource.getContentAsByteArray());
    return file;
  }

  /**
   * Saves all files (may be nested) at the given path in the resources directory to the
   * given temporary path.
   */
  public static void copyClasspathFiles(Path tempPath, String resourcesPathString)
      throws IOException {
    PathMatchingResourcePatternResolver scanner = new PathMatchingResourcePatternResolver();
    Resource[] resources = scanner.getResources(resourcesPathString + "/**/*");

    if (resources == null || resources.length == 0) {
      throw new IOException(resourcesPathString + " resources not found");
    }

    Files.createDirectories(tempPath);

    for (Resource resource : resources) {
      String filename = resource.getFilename();
      if (filename == null || filename.isBlank() || filename.endsWith("/")) {
        continue;
      }
      if (resource.getURL().getProtocol().equalsIgnoreCase("file")
          && Files.isDirectory(resource.getFile().toPath())) {
        continue;
      }
      Path targetPath = tempPath.resolve(filename);
      if (resource.getURL().getProtocol().equalsIgnoreCase("file")) {
        Files.copy(resource.getFile().toPath(), targetPath, StandardCopyOption.REPLACE_EXISTING);
      }
      else {
        try (InputStream inputStream = resource.getInputStream()) {
          Files.copy(inputStream, targetPath, StandardCopyOption.REPLACE_EXISTING);
        }
      }
    }

  }

  /**
   * Converts XSD files at the given path in the resources directory to source objects
   * that can be used for validation.
   */
  public static Source[] getClasspathXsdSources(String resourcesPathString) throws IOException {
    PathMatchingResourcePatternResolver scanner = new PathMatchingResourcePatternResolver();
    Resource[] resources = scanner.getResources(resourcesPathString + "/**/*.xsd");

    if (resources == null || resources.length == 0) {
      throw new IOException(resourcesPathString + " resources not found");
    }

    int i = 0;
    Source[] sources = new Source[resources.length];

    for (Resource resource : resources) {
      sources[i++] = new StreamSource(resource.getURI().toString());
    }

    return sources;
  }

  /**
   * Converts an XML text file to a DOM document with nodes and other DOM objects.
   */
  public static Document getDocument(File file)
      throws ParserConfigurationException, SAXException, IOException  {
    DocumentBuilderFactory factory = getSecureDocumentBuilderFactory();
    DocumentBuilder db = factory.newDocumentBuilder();
    Document document = db.parse(file);
    return document;
  }

  /**
   * Parses an XML Catalog while permitting its legacy document type declaration.
   *
   * <p>The catalog DTD is never fetched: external entities and external subsets are replaced
   * with an empty local source. This preserves compatibility with OASIS catalog files without
   * permitting external resource access.
   *
   * @param file catalog file to parse
   * @return parsed catalog document
   * @throws ParserConfigurationException when secure parser configuration is unavailable
   * @throws SAXException when the catalog is malformed
   * @throws IOException when the catalog cannot be read
   */
  public static Document getSecureCatalogDocument(File file)
      throws ParserConfigurationException, SAXException, IOException {
    DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
    factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
    factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
    factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
    factory.setXIncludeAware(false);
    factory.setExpandEntityReferences(false);
    DocumentBuilder builder = factory.newDocumentBuilder();
    builder.setEntityResolver((publicId, systemId) -> new InputSource(new StringReader("")));
    return builder.parse(file);
  }

  /**
   * Creates a secure SAX-backed source for XML validation.
   *
   * <p>The reader permits a document type declaration so standards-based XML catalogs remain
   * valid, but resolves every external entity and external subset to an empty local source. This
   * prevents network and filesystem access while preserving the input document's normal XML
   * validation behavior.
   *
   * @param file XML file to read
   * @return secure SAX source backed by the given file
   * @throws SAXException when the secure SAX reader cannot be configured
   */
  public static Source getSecureXmlSource(File file) throws SAXException {
    try {
      SAXParserFactory factory = SAXParserFactory.newInstance();
      factory.setNamespaceAware(true);
      factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
      factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
      factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
      factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);

      XMLReader reader = factory.newSAXParser().getXMLReader();
      reader.setEntityResolver((publicId, systemId) ->
          new InputSource(new StringReader("")));

      InputSource input = new InputSource(file.toURI().toString());
      SAXSource source = new SAXSource(reader, input);
      source.setSystemId(file.toURI().toString());
      return source;
    }
    catch (ParserConfigurationException exception) {
      throw new SAXException("Unable to configure secure XML validation", exception);
    }
  }

  /**
   * Creates a namespace-aware XML parser that rejects external entity expansion and DTDs.
   *
   * @return securely configured document-builder factory
   * @throws ParserConfigurationException if a required parser restriction is unavailable
   */
  public static DocumentBuilderFactory getSecureDocumentBuilderFactory()
      throws ParserConfigurationException {
    DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
    factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
    factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
    factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
    factory.setXIncludeAware(false);
    factory.setExpandEntityReferences(false);
    return factory;
  }

  /**
   * Creates an XML Schema factory that permits only local schema resources.
   *
   * @return securely configured schema factory
   */
  public static SchemaFactory getSecureSchemaFactory() {
    return getSecureSchemaFactory(null);
  }

  /**
   * Creates an XML Schema factory restricted to resources below an optional directory.
   *
   * <p>The directory restriction is used for uploaded archives. It prevents a relative schema
   * import from escaping the extracted archive while preserving packaged {@code jar:file:}
   * resources for the application-wide validator when no directory is supplied.
   *
   * @param allowedDirectory directory that imported file resources must remain below, or null to
   *     allow local file and packaged jar resources
   * @return securely configured schema factory
   */
  public static SchemaFactory getSecureSchemaFactory(Path allowedDirectory) {
    SchemaFactory factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
    try {
      factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
    }
    catch (org.xml.sax.SAXNotRecognizedException | org.xml.sax.SAXNotSupportedException exception) {
      // Continue with the resolver and any access properties supported by this provider.
    }
    try {
      factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
    }
    catch (org.xml.sax.SAXNotRecognizedException | org.xml.sax.SAXNotSupportedException exception) {
      // Older Xerces implementations do not expose this optional property.
    }
    try {
      factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "file,jar");
    }
    catch (org.xml.sax.SAXNotRecognizedException | org.xml.sax.SAXNotSupportedException exception) {
      // The resolver below provides the equivalent local-resource boundary.
    }
    factory.setResourceResolver(new LocalResourceResolver(allowedDirectory));
    return factory;
  }

  /**
   * Allows schema imports only when their resolved resource remains local to the application or
   * uploaded temporary directory.
   */
  private static class LocalResourceResolver implements LSResourceResolver {

    private final Path allowedDirectory;

    /**
     * Creates a resolver with an optional archive extraction boundary.
     *
     * @param allowedDirectory directory that resolved file resources must remain below
     */
    private LocalResourceResolver(Path allowedDirectory) {
      this.allowedDirectory = allowedDirectory == null
          ? null : allowedDirectory.toAbsolutePath().normalize();
    }

    @Override
    public org.w3c.dom.ls.LSInput resolveResource(String type, String namespaceUri,
        String publicId, String systemId, String baseUri) {
      String resolvedSystemId = systemId;
      try {
        if (baseUri != null && systemId != null) {
          resolvedSystemId = URI.create(baseUri).resolve(systemId).toString();
        }
        else if (resolvedSystemId == null) {
          resolvedSystemId = baseUri;
        }
      }
      catch (IllegalArgumentException exception) {
        throw new LSException(LSException.PARSE_ERR,
            "Invalid external schema resource: " + systemId);
      }

      if (resolvedSystemId == null || isAllowedResource(resolvedSystemId)) {
        return null;
      }

      throw new LSException(LSException.PARSE_ERR,
          "External schema resource blocked: " + resolvedSystemId);
    }

    /**
     * Determines whether a resource URI uses an allowed local scheme.
     */
    private boolean isAllowedResource(String resource) {
      if (!isLocalResource(resource)) {
        return false;
      }
      if (allowedDirectory == null) {
        return true;
      }

      try {
        URI uri = URI.create(resource);
        if (!"file".equalsIgnoreCase(uri.getScheme())) {
          return false;
        }
        Path resolvedPath = Path.of(uri).toAbsolutePath().normalize();
        if (!resolvedPath.startsWith(allowedDirectory)) {
          return false;
        }

        // A symlink can otherwise make a normalized path appear contained while resolving outside
        // the extracted archive.
        if (Files.exists(resolvedPath)) {
          Path realDirectory = allowedDirectory.toRealPath();
          Path realPath = resolvedPath.toRealPath();
          return realPath.startsWith(realDirectory);
        }
        return true;
      }
      catch (IOException | IllegalArgumentException exception) {
        return false;
      }
    }

    /**
     * Determines whether a resource URI uses an allowed local scheme.
     */
    private boolean isLocalResource(String resource) {
      try {
        URI uri = URI.create(resource);
        String scheme = uri.getScheme();
        if (scheme == null || scheme.equalsIgnoreCase("file")) {
          return true;
        }
        return scheme.equalsIgnoreCase("jar")
            && uri.getSchemeSpecificPart().toLowerCase(Locale.ROOT).startsWith("file:");
      }
      catch (IllegalArgumentException exception) {
        return false;
      }
    }
  }

  /**
   * Gets an object that can be used to evaluate xPath expressions that binds
   * namespace prefixes `xs` and `ct` to the URIs for XML Schema and the NIEM
   * conformance targets attribute.
   *
   * @todo Fix conformance target support for 6.0
   */
  public static XPath getXpath() throws ParserConfigurationException, SAXException, IOException {

    SimpleNamespaceContext namespaceContext = new SimpleNamespaceContext();
    namespaceContext.bindNamespaceUri("xs", XML_SCHEMA_NAMESPACE);
    namespaceContext.bindNamespaceUri("ct", NIEM_CONFORMANCE_TARGETS_NAMESPACE_3);

    XPath xpath = XPathFactory.newInstance().newXPath();
    xpath.setNamespaceContext(namespaceContext);

    return xpath;

  }

  /**
   * Gets a schema-level attribute using its XML namespace contract.
   *
   * <p>{@code targetNamespace} is an unqualified XML Schema attribute. The NIEM
   * {@code conformanceTargets} attribute is normally qualified by the NIEM 3-5 or NIEM 6
   * conformance-target namespace. An unqualified form is retained as a compatibility fallback
   * for older submitted schemas, but an attribute from an unrelated namespace is ignored.
   *
   * @param document parsed XML Schema document
   * @param xpath retained for source compatibility with existing callers
   * @param attributeName schema-level attribute local name
   * @return attribute value, or null when the contractually valid attribute is absent
   * @throws XPathExpressionException retained for source compatibility with existing callers
   */
  public static String getXsdRootAttributeValue(Document document, XPath xpath,
      String attributeName) throws XPathExpressionException {
    Element root = document == null ? null : document.getDocumentElement();
    if (root == null || !XML_SCHEMA_NAMESPACE.equals(root.getNamespaceURI())
        || !"schema".equals(root.getLocalName())) {
      return null;
    }

    if ("targetNamespace".equals(attributeName)) {
      return thisAttributeValue(root, null, attributeName);
    }
    if ("conformanceTargets".equals(attributeName)) {
      String value = thisAttributeValue(root, NIEM_CONFORMANCE_TARGETS_NAMESPACE_3,
          attributeName);
      if (value == null) {
        value = thisAttributeValue(root, NIEM_CONFORMANCE_TARGETS_NAMESPACE_6, attributeName);
      }
      return value == null ? thisAttributeValue(root, null, attributeName) : value;
    }
    return thisAttributeValue(root, null, attributeName);
  }

  /**
   * Reads an attribute only when its namespace and local name match.
   */
  private static String thisAttributeValue(Element element, String namespace, String localName) {
    if (!element.hasAttributeNS(namespace, localName)) {
      return null;
    }
    return element.getAttributeNS(namespace, localName);
  }

  /**
   * Gets a NodeList for all nodes matching the given xPath expression.
   */
  public static NodeList getXpathResults(Document document, XPath xpath, String expression)
      throws XPathExpressionException {
    NodeList nodeList = (NodeList) xpath.evaluate(expression, document, XPathConstants.NODESET);
    return nodeList;
  }

  /**
   * Gets the node at the given xPath expression.
   */
  public static Node getXpathResult(Document document, XPath xpath, String expression)
      throws XPathExpressionException {
    Node node = (Node) xpath.evaluate(expression, document, XPathConstants.NODE);
    return node;
  }

  /**
   * Gets the text content of the node at the given xPath expression.
   */
  public static String getXpathResultText(Document document, XPath xpath, String expression)
      throws XPathExpressionException {
    Node node = (Node) xpath.evaluate(expression, document, XPathConstants.NODE);
    return node == null ? null : node.getTextContent();
  }

}
