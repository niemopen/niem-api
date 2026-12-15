
package gov.niem.tools.api.validation.web;

import gov.niem.tools.api.core.utils.ResponseUtils;
import gov.niem.tools.api.validation.xml.catalog.XmlCatalogService;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * REST resource operations for OASIS XML catalogs.
 */
@RestController
@RequestMapping(value = "/xml-catalog", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
@Tag(name = "XML Catalog", description = "Create OASIS XML catalogs.")
@ApiResponse(responseCode = "200", description = "Success",
    content = @Content(mediaType = MediaType.APPLICATION_XML_VALUE))
@ApiResponse(responseCode = "400", description = "Bad Request", content = @Content)
@ApiResponse(responseCode = "415", description = "Unsupported Media Type", content = @Content)
@ApiResponse(responseCode = "500", description = "Error", content = @Content)
public class XmlCatalogController {

  @Autowired
  XmlCatalogService xmlCatalogService;

  /**
   * Creates an XML catalog from every XSD in an uploaded ZIP archive.
   *
   * @param file XSD ZIP archive
   * @param catalogPath optional intended archive-relative catalog path
   * @return generated catalog with its intended path in a response header
   */
  @PostMapping
  public ResponseEntity<byte[]> createXmlCatalog(
      @Parameter(name = "file", description = "An XSD ZIP archive.")
      @RequestPart(name = "file") MultipartFile file,
      @RequestParam(required = false) String catalogPath) throws Exception {
    XmlCatalogService.GeneratedCatalog catalog = xmlCatalogService.generate(file, catalogPath);
    return ResponseUtils.getResponseFileXml(catalog.bytes(), XmlCatalogService.CATALOG_FILENAME,
        "X-XML-Catalog-Path", catalog.path());
  }
}
