
package gov.niem.tools.api.validation.xml.catalog;

import gov.niem.tools.api.validation.base.ValidationUtils;

import java.io.File;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Resolves XML Catalog dependencies needed while evaluating archive schemas.
 *
 * <p>This service deliberately reports only dependencies declared by the schema being evaluated.
 * Unrelated catalog diagnostics remain the responsibility of the general XML Catalog validator.
 */
@Service
public class XmlCatalogDependencyService {

  /** XML Schema namespace URI. */
  private static final String XML_SCHEMA_NAMESPACE = "http://www.w3.org/2001/XMLSchema";

  /** XML Catalog namespace URI. */
  private static final String CATALOG_NAMESPACE =
      "urn:oasis:names:tc:entity:xmlns:xml:catalog";

  /**
   * Stores a catalog URI and the directory from which its relative value is resolved.
   */
  private record CatalogMapping(String location, Path baseDirectory) {
  }

  /**
   * Describes a catalog dependency that prevents reliable evaluation.
   *
   * @param reasonCode machine-readable dependency outcome
   * @param message diagnostic detail
   */
  public record CatalogDependency(String reasonCode, String message) {
  }

  /**
   * Finds an imported namespace whose effective catalog mapping is unavailable.
   *
   * @param schema schema whose imported namespaces are required
   * @param catalog effective catalog supplied to the evaluator
   * @param allowedRoot archive extraction root, or null for non-archive validation
   * @return unavailable dependency diagnostic, or null when imported namespaces are resolvable
   * @throws Exception when the schema or catalog cannot be inspected
   */
  public CatalogDependency findUnavailableDependency(File schema, File catalog, Path allowedRoot)
      throws Exception {
    Document schemaDocument = ValidationUtils.getDocument(schema);
    NodeList imports = schemaDocument.getElementsByTagNameNS(XML_SCHEMA_NAMESPACE, "import");
    Map<String, CatalogMapping> mappings = new LinkedHashMap<>();
    Path normalizedRoot = this.normalizeRoot(allowedRoot);
    this.collectCatalogMappings(catalog.toPath().toAbsolutePath().normalize(), normalizedRoot,
        new HashSet<>(), mappings);

    for (int index = 0; index < imports.getLength(); index++) {
      Element importElement = (Element) imports.item(index);
      String namespace = importElement.getAttribute("namespace");
      if (namespace == null || namespace.isBlank()) {
        continue;
      }

      CatalogMapping mapping = mappings.get(namespace);
      if (mapping == null || mapping.location().isBlank()) {
        return new CatalogDependency("xml_catalog_unresolved_namespace",
            "XML Catalog has no usable mapping for imported namespace " + namespace + ".");
      }

      CatalogDependency dependency = this.checkMapping(namespace, mapping, normalizedRoot);
      if (dependency != null) {
        return dependency;
      }
    }
    return null;
  }

  /**
   * Checks one namespace mapping for URI and local-file safety.
   */
  private CatalogDependency checkMapping(String namespace, CatalogMapping mapping,
      Path allowedRoot) {
    String location = mapping.location();
    URI targetUri;
    try {
      targetUri = URI.create(location);
    }
    catch (IllegalArgumentException exception) {
      return this.unresolved(namespace, "mapping is invalid");
    }

    Path target;
    if (targetUri.isAbsolute() || this.isAbsolutePath(location)) {
      return this.external(namespace, "mapping targets an external resource");
    }
    try {
      target = mapping.baseDirectory()
          .resolve(location.replace('\\', '/')).normalize();
    }
    catch (RuntimeException exception) {
      return this.unresolved(namespace, "mapping is invalid");
    }

    if (!this.isWithinRoot(target, allowedRoot)) {
      return this.external(namespace, "mapping escapes the allowed archive directory");
    }
    if (!Files.isRegularFile(target)) {
      return this.unresolved(namespace, "mapping does not resolve to a local resource");
    }
    return null;
  }

  /**
   * Collects URI mappings from a catalog and safe local nextCatalog documents.
   */
  private void collectCatalogMappings(Path catalog, Path allowedRoot, Set<Path> visited,
      Map<String, CatalogMapping> mappings) throws Exception {
    Path normalizedCatalog = catalog.toAbsolutePath().normalize();
    if (!visited.add(normalizedCatalog) || !Files.isRegularFile(normalizedCatalog)
        || !this.isWithinRoot(normalizedCatalog, allowedRoot)) {
      return;
    }

    Document document = ValidationUtils.getSecureCatalogDocument(normalizedCatalog.toFile());
    NodeList uriNodes = document.getElementsByTagNameNS(CATALOG_NAMESPACE, "uri");
    for (int index = 0; index < uriNodes.getLength(); index++) {
      Element uri = (Element) uriNodes.item(index);
      String name = uri.getAttribute("name");
      if (!name.isBlank()) {
        mappings.putIfAbsent(name, new CatalogMapping(uri.getAttribute("uri"),
            normalizedCatalog.getParent()));
      }
    }

    NodeList nextNodes = document.getElementsByTagNameNS(CATALOG_NAMESPACE, "nextCatalog");
    for (int index = 0; index < nextNodes.getLength(); index++) {
      Element next = (Element) nextNodes.item(index);
      Path nextCatalog = this.resolveLocalCatalogTarget(normalizedCatalog,
          next.getAttribute("catalog"), allowedRoot);
      if (nextCatalog != null) {
        this.collectCatalogMappings(nextCatalog, allowedRoot, visited, mappings);
      }
    }
  }

  /**
   * Resolves a local nextCatalog path while retaining the archive boundary.
   */
  private Path resolveLocalCatalogTarget(Path catalog, String location, Path allowedRoot) {
    try {
      URI uri = URI.create(location);
      if (uri.isAbsolute() || this.isAbsolutePath(location)) {
        return null;
      }
      Path target = catalog.getParent().resolve(location.replace('\\', '/')).normalize();
      return this.isWithinRoot(target, allowedRoot) ? target : null;
    }
    catch (RuntimeException exception) {
      return null;
    }
  }

  /**
   * Normalizes an optional archive boundary.
   */
  private Path normalizeRoot(Path allowedRoot) {
    return allowedRoot == null ? null : allowedRoot.toAbsolutePath().normalize();
  }

  /**
   * Detects platform-specific absolute paths without allowing malformed paths to escape checks.
   */
  private boolean isAbsolutePath(String location) {
    try {
      return location.startsWith("/") || Path.of(location).isAbsolute();
    }
    catch (RuntimeException exception) {
      return true;
    }
  }

  /**
   * Checks lexical and real-path containment when a resource exists.
   */
  private boolean isWithinRoot(Path path, Path root) {
    if (root == null) {
      return true;
    }
    Path normalizedPath = path.toAbsolutePath().normalize();
    Path normalizedRoot = root.toAbsolutePath().normalize();
    if (!normalizedPath.startsWith(normalizedRoot)) {
      return false;
    }
    try {
      if (Files.exists(normalizedRoot) && Files.exists(normalizedPath)) {
        return normalizedPath.toRealPath().startsWith(normalizedRoot.toRealPath());
      }
    }
    catch (java.io.IOException exception) {
      return false;
    }
    return true;
  }

  /**
   * Creates an unresolved dependency diagnostic.
   */
  private CatalogDependency unresolved(String namespace, String detail) {
    return new CatalogDependency("xml_catalog_unresolved_namespace",
        "XML Catalog mapping for imported namespace " + namespace + " " + detail + ".");
  }

  /**
   * Creates an external or unsafe dependency diagnostic.
   */
  private CatalogDependency external(String namespace, String detail) {
    return new CatalogDependency("xml_catalog_external_target",
        "XML Catalog mapping for imported namespace " + namespace + " " + detail + ".");
  }
}
