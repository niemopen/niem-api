
package gov.niem.tools.api.validation.xml.catalog;

import gov.niem.tools.api.core.exceptions.BadRequestException;
import gov.niem.tools.api.core.utils.FileUtils;
import gov.niem.tools.api.core.utils.ZipUtils;
import gov.niem.tools.api.validation.base.ValidationUtils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Creates archive-local OASIS XML catalogs from XSD ZIP uploads.
 */
@Service
public class XmlCatalogService {

  /** XML Catalog namespace URI. */
  private static final String CATALOG_NAMESPACE =
      "urn:oasis:names:tc:entity:xmlns:xml:catalog";

  /** Filename used for generated catalogs. */
  public static final String CATALOG_FILENAME = "xml-catalog.xml";

  /**
   * Generated catalog response data.
   *
   * @param bytes serialized XML Catalog
   * @param path intended archive-relative catalog path
   */
  public record GeneratedCatalog(byte[] bytes, String path) {
  }

  /**
   * Creates a catalog for the XSD files in an uploaded ZIP archive.
   *
   * @param upload XSD ZIP upload
   * @param requestedPath optional intended catalog path
   * @return serialized catalog and its intended archive-relative path
   * @throws Exception when the upload is invalid or a schema cannot be read
   */
  public GeneratedCatalog generate(MultipartFile upload, String requestedPath) throws Exception {
    ValidationUtils.requireNonEmptyUpload(upload);
    if (!"zip".equals(FileUtils.getFileExtension(upload))) {
      throw new BadRequestException("An XSD ZIP archive is required.");
    }

    Path tempPath = ValidationUtils.createTempFolder();
    try {
      Path zipPath = FileUtils.saveFile(upload, tempPath);
      Path archivePath = tempPath.resolve("archive");
      Files.createDirectories(archivePath);
      ZipUtils.unzip(zipPath, archivePath);

      List<Path> schemaPaths = FileUtils.getFilePathsFromDirWithExtension(archivePath, ".xsd")
          .stream()
          .sorted(Comparator.comparing(path -> archivePath.relativize(path).toString()))
          .toList();
      if (schemaPaths.isEmpty()) {
        throw new BadRequestException("ZIP archive contains no XSD schemas");
      }

      return this.createCatalog(archivePath, schemaPaths, requestedPath, true);
    }
    finally {
      FileUtils.deleteTempDirQuietly(tempPath);
    }
  }

  /**
   * Creates a temporary catalog for files already extracted by a validation workflow.
   *
   * @param schemaFiles extracted XSD files to map
   * @return temporary archive-local catalog file; the caller owns cleanup
   * @throws Exception when a catalog cannot be generated
   */
  public File generateTemporary(List<File> schemaFiles) throws Exception {
    if (schemaFiles == null || schemaFiles.isEmpty()) {
      throw new BadRequestException("At least one XSD schema is required.");
    }
    List<Path> paths = schemaFiles.stream()
        .filter(file -> file != null && file.isFile())
        .map(file -> file.toPath())
        .sorted(Comparator.comparing(Path::toString))
        .toList();
    if (paths.isEmpty()) {
      throw new BadRequestException("At least one XSD schema is required.");
    }

    Path base = this.findCommonParent(paths);
    GeneratedCatalog generated = this.createCatalog(base, paths, CATALOG_FILENAME, false);
    File catalog = Files.createTempFile(base, ".validation-catalog-", ".xml").toFile();
    Files.write(catalog.toPath(), generated.bytes());
    return catalog;
  }

  /**
   * Generates the serialized catalog representation shared by all output adapters.
   *
   * @param archivePath root used for archive-relative mapping paths
   * @param schemaPaths XSD files to inspect
   * @param requestedPath requested catalog path, or null to derive one
   * @return serialized catalog and its intended path
   * @throws Exception when the schemas cannot be inspected or the catalog cannot be serialized
   */
  private GeneratedCatalog createCatalog(Path archivePath, List<Path> schemaPaths,
      String requestedPath, boolean requireTargetNamespace) throws Exception {
    if (schemaPaths == null || schemaPaths.isEmpty()) {
      throw new BadRequestException("ZIP archive contains no XSD schemas");
    }
    String catalogPath = this.resolveCatalogPath(archivePath, schemaPaths, requestedPath);
    Map<String, String> schemas = this.getSchemaMappings(archivePath, schemaPaths);
    if (requireTargetNamespace && schemas.isEmpty()) {
      throw new BadRequestException("ZIP archive contains no XSD target namespaces");
    }
    byte[] catalog = this.serializeCatalog(schemas, catalogPath, archivePath);
    return new GeneratedCatalog(catalog, catalogPath);
  }

  /**
   * Finds target namespaces and rejects ambiguous mappings.
   */
  private Map<String, String> getSchemaMappings(Path archivePath, List<Path> schemaPaths)
      throws Exception {
    Map<String, String> mappings = new LinkedHashMap<>();
    for (Path schemaPath : schemaPaths) {
      Document document;
      try {
        document = ValidationUtils.getDocument(schemaPath.toFile());
      }
      catch (Exception exception) {
        // Leave malformed schemas for the owning validator to report with file context.
        continue;
      }
      Element root = document.getDocumentElement();
      String targetNamespace = root.getAttribute("targetNamespace");
      if (targetNamespace == null || targetNamespace.isBlank()) {
        continue;
      }
      String relativePath = this.toArchivePath(archivePath.relativize(schemaPath));
      String previous = mappings.putIfAbsent(targetNamespace, relativePath);
      if (previous != null && !previous.equals(relativePath)) {
        throw new BadRequestException("Multiple XSD schemas have target namespace: "
            + targetNamespace);
      }
    }
    return mappings;
  }

  /**
   * Finds the deepest common directory for extracted schema files.
   */
  private Path findCommonParent(List<Path> paths) throws IOException {
    Path common = paths.get(0).toFile().getCanonicalFile().toPath().getParent();
    for (Path path : paths) {
      Path parent = path.toFile().getCanonicalFile().toPath().getParent();
      while (common != null && !parent.startsWith(common)) {
        common = common.getParent();
      }
    }
    return common == null ? paths.get(0).toAbsolutePath().getParent() : common;
  }

  /**
   * Resolves the requested catalog path or derives the common schema parent.
   */
  private String resolveCatalogPath(Path archivePath, List<Path> schemaPaths,
      String requestedPath) {
    if (requestedPath != null && !requestedPath.isBlank()) {
      String normalized = this.validateRelativePath(requestedPath);
      if (normalized.endsWith("/")) {
        return normalized + CATALOG_FILENAME;
      }
      return normalized;
    }

    Path commonParent = archivePath.relativize(schemaPaths.get(0)).getParent();
    for (int index = 1; index < schemaPaths.size(); index++) {
      Path schemaParent = archivePath.relativize(schemaPaths.get(index)).getParent();
      commonParent = this.commonParent(commonParent, schemaParent);
    }
    String parent = commonParent == null ? "" : this.toArchivePath(commonParent);
    return parent.isEmpty() ? CATALOG_FILENAME : parent + "/" + CATALOG_FILENAME;
  }

  /**
   * Finds the deepest directory shared by two relative paths.
   */
  private Path commonParent(Path first, Path second) {
    if (first == null || second == null) {
      return null;
    }
    int count = Math.min(first.getNameCount(), second.getNameCount());
    int matching = 0;
    while (matching < count && first.getName(matching).equals(second.getName(matching))) {
      matching++;
    }
    return matching == 0 ? null : first.subpath(0, matching);
  }

  /**
   * Serializes catalog entries relative to the intended catalog directory.
   */
  private byte[] serializeCatalog(Map<String, String> mappings, String catalogPath,
      Path archivePath) throws IOException, TransformerException {
    try {
      Document document = ValidationUtils.getSecureDocumentBuilderFactory()
          .newDocumentBuilder().newDocument();
      Element catalog = document.createElementNS(CATALOG_NAMESPACE, "catalog");
      catalog.setPrefix("");
      catalog.setAttribute("xmlns", CATALOG_NAMESPACE);
      document.appendChild(catalog);

      Path catalogParent = Path.of(catalogPath).getParent();
      if (catalogParent == null) {
        catalogParent = Path.of("");
      }
      for (Map.Entry<String, String> mapping : mappings.entrySet()) {
        Path schemaPath = Path.of(mapping.getValue());
        Path relative = catalogParent.relativize(schemaPath);
        Element uri = document.createElementNS(CATALOG_NAMESPACE, "uri");
        uri.setAttribute("name", mapping.getKey());
        uri.setAttribute("uri", this.toArchivePath(relative));
        catalog.appendChild(uri);
      }

      TransformerFactory factory = TransformerFactory.newInstance();
      factory.setFeature(javax.xml.XMLConstants.FEATURE_SECURE_PROCESSING, true);
      Transformer transformer = factory.newTransformer();
      transformer.setOutputProperty(OutputKeys.ENCODING, StandardCharsets.UTF_8.name());
      transformer.setOutputProperty(OutputKeys.INDENT, "yes");
      java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
      transformer.transform(new DOMSource(document), new StreamResult(output));
      return output.toByteArray();
    }
    catch (javax.xml.parsers.ParserConfigurationException exception) {
      throw new IOException("Unable to create XML catalog document", exception);
    }
  }

  /**
   * Validates a user-supplied archive-relative POSIX path.
   */
  private String validateRelativePath(String path) {
    String normalized = path.replace('\\', '/');
    if (normalized.startsWith("/") || normalized.matches("^[A-Za-z]:.*")
        || normalized.contains("://")) {
      throw new BadRequestException("Catalog path must be archive-relative.");
    }
    List<String> segments = new ArrayList<>();
    for (String segment : normalized.split("/", -1)) {
      if (segment.isBlank() || segment.equals(".")) {
        continue;
      }
      if (segment.equals("..")) {
        if (segments.isEmpty()) {
          throw new BadRequestException("Catalog path must remain inside the archive.");
        }
        segments.remove(segments.size() - 1);
      }
      else {
        segments.add(segment);
      }
    }
    if (segments.isEmpty()) {
      return "";
    }
    String result = String.join("/", segments);
    return normalized.endsWith("/") ? result + "/" : result;
  }

  /**
   * Converts a platform path into an archive-relative POSIX path.
   */
  private String toArchivePath(Path path) {
    return path.toString().replace('\\', '/');
  }
}
