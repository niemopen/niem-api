package gov.niem.tools.api.transform;

import gov.niem.tools.api.core.exceptions.BadRequestException;
import gov.niem.tools.api.core.utils.CmfUtils;
import gov.niem.tools.api.core.utils.FileUtils;
import gov.niem.tools.api.core.utils.ZipUtils;

import org.mitre.niem.cmf.CMFException;
import org.mitre.niem.cmf.Model;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import lombok.extern.log4j.Log4j2;
import net.lingala.zip4j.exception.ZipException;
import org.mitre.niem.json.ModelToJSONSchema;
import org.mitre.niem.rdf.ModelToRDF;
import org.mitre.niem.xml.XMLSchemaException;
import org.mitre.niem.xsd.ModelFromXSD;
import org.mitre.niem.xsd.ModelToXSDModel;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Operations to support model transformations.
 */
@Log4j2
@Service
public class TransformService {

  /**
   * Convert the input file from the given 'from' format to the given 'to'
   * format.  Saves the output to a temporary directory.
   *
   * @param from - A supported NIEM model format to be transformed
   * @param to - A supported NIEM model format to be transformed into
   * @param multipartInputFile - A file or files to be transformed
   */
  public byte[] transform(TransformFrom from, TransformTo to, MultipartFile multipartInputFile)
      throws Exception {

    log.info(String.format("Transform %s from %s to %s",
        FileUtils.getFilename(multipartInputFile), from, to));

    // Get the input filename base and extension
    String inputFilenameBase = FileUtils.getFilenameBase(multipartInputFile);
    String inputExtension = FileUtils.getFileExtension(multipartInputFile);

    // Verify user input
    checkInput(from, to, inputExtension);

    // Convert input to CMF
    Model cmf = this.loadInput(from, multipartInputFile, inputExtension);

    // Transformation optional step:
    // TODO: Support CMF to simple CMF transforms

    // Convert CMF to the user-selected format
    // TODO: Model should store model name
    byte[] bytes = this.generateOutput(cmf, to, inputFilenameBase, inputExtension);
    return bytes;

  }

  /**
   * Checks to make sure user input is valid.
   *
   * @param from - A supported NIEM model format to be transformed
   * @param to - A supported NIEM model format to be transformed into
   * @param inputExtension - The file extension of the model to be transformed
   */
  public static void checkInput(TransformFrom from, TransformTo to, String inputExtension)
      throws BadRequestException {
    // Check that the input file extension is valid for the given from parameter
    checkInputFileExtension(from, inputExtension);
  }

  /**
   * Check if the input file has a valid extension for a transformation.
   * Throw a BadRequestException if the check fails.
   *
   * @param from - A supported NIEM model format to be transformed
   * @param inputExtension - The file extension of the model to be transformed
   */
  public static void checkInputFileExtension(TransformFrom from, String inputExtension)
      throws BadRequestException {
    String normalizedExtension = inputExtension.toLowerCase(Locale.ROOT);
    switch (from) {
      case xsd:
        if (normalizedExtension.equals("xsd") || normalizedExtension.equals("zip")) {
          return;
        }
        break;
      case cmf:
        if (normalizedExtension.equals("cmf") || normalizedExtension.equals("cmf.xml")) {
          return;
        }
        break;
      default:
        break;
    }

    String msg = String.format("A file with extension .%s is not a valid input for transforming a model from %s", inputExtension, from.toString());

    throw new BadRequestException(msg);
  }

  /**
   * Convert the input file from the given `from` format to the given
   * `to` format.
   */
  public Model loadInput(TransformFrom from, MultipartFile multipartInputFile,
      String inputExtension) throws Exception {

    Path tempInputFolder = FileUtils.createTempDir("transform-load-input");
    Path extractedInputFolder = null;
    try {
      // Save the input multipart file to a new temporary file
      Path inputFile = FileUtils.saveFile(multipartInputFile, tempInputFolder);
      log.debug("User input saved to " + inputFile.toAbsolutePath().toString());

      Model cmf;

      switch (from) {
        case xsd:
          // Read one or more XML schemas and load into a new CMF model.
          List<Path> files = new ArrayList<Path>();

          // Extract to a new temporary folder if input is a zip file
          if (inputExtension.equals("zip")) {
            try {
              extractedInputFolder = ZipUtils.unzip(inputFile);
            }
            catch (ZipException exception) {
              String message = "Unable to parse ZIP archive: " + exception.getMessage();
              throw new BadRequestException(message);
            }
          }

          switch (inputExtension) {
            case "xsd":
              // Read a single XSD file into the CMF model
              files.add(inputFile);
              break;
            case "zip":
              // Read a folder with multiple XML schemas into the CMF model
              files = FileUtils.getFilePathsFromDirWithExtension(extractedInputFolder, "xsd");
              files.removeIf(file -> file.getFileName().toString()
                  .equalsIgnoreCase("localTerminology.xsd"));

              // Zip folder may also contain xml-catalog.xml files
              List<Path> catalogs = FileUtils.getFilePathsFromDirWithFilename(extractedInputFolder,
                  "xml-catalog.xml");
              files.addAll(catalogs);
              boolean hasSchema = files.stream()
                  .anyMatch(path -> FileUtils.getFileExtension(path).equals("xsd"));
              if (!hasSchema) {
                throw new BadRequestException("ZIP archive contains no usable XSD schemas");
              }
              break;
            default:
              // Handle unexpected input format for a transformation from XSD
              String message = String.format("%s is not supported as an input format for a NIEM transformation from XSD", inputExtension);
              throw new BadRequestException(message);
          }

          try {
            ModelFromXSD modelFromXsd = new ModelFromXSD();
            cmf = modelFromXsd.createModel(files.stream()
                .map(path -> path.toString())
                .toArray(String[]::new)
            );
          }
          catch (XMLSchemaException | CMFException exception) {
            throw new BadRequestException("Unable to parse XML schema: " + exception.getMessage());
          }

          break;

        case cmf:
          cmf = CmfUtils.loadCmf(multipartInputFile);
          break;

        default:
          // Handle unexpected input cases
          String message = String.format("%s is not supported as a NIEM transformation input", from);
          throw new BadRequestException(message);
      }

      return cmf;
    }
    finally {
      FileUtils.deleteTempDirQuietly(extractedInputFolder);
      FileUtils.deleteTempDirQuietly(tempInputFolder);
    }

  }

  /**
   * Second pass of transformation. Convert the input file from the given
   * `from` format to the given `to` format.
   */
  public byte[] generateOutput(Model model, TransformTo to, String filenameBase,
      String inputExtension) throws Exception {

    ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
    OutputStreamWriter outputStreamWriter = new OutputStreamWriter(byteArrayOutputStream,
        StandardCharsets.UTF_8);

    String results = null;

    switch (to) {
      case cmf:
        results = CmfUtils.generateString(model);
        break;

      case rdf:
        ModelToRDF m2r = new ModelToRDF(model);
        m2r.writeRDF(outputStreamWriter);
        outputStreamWriter.flush();
        results = byteArrayOutputStream.toString(StandardCharsets.UTF_8);
        break;

      case xsd:
        outputStreamWriter.close();
        Boolean returnSingleFile = inputExtension.equalsIgnoreCase("xsd");
        return generateXsdOutput(model, filenameBase, returnSingleFile);

      case json_schema:
        ModelToJSONSchema modelToJson = new ModelToJSONSchema(model);
        modelToJson.writeSchema(outputStreamWriter);
        outputStreamWriter.flush();
        results = byteArrayOutputStream.toString(StandardCharsets.UTF_8);
        break;

      default:
        break;
    }

    outputStreamWriter.close();

    if (results == null) {
      throw new Exception("Transform results are null");
    }

    return results.getBytes(StandardCharsets.UTF_8);

  }

  /**
   * Second pass of transformation for XSD output. Generate XML Schema files
   * from a CMF model and zip the results.
   *
   * @param returnSingleXsd - True to return a single XSD file with the
   *      given name (filenameBase) instead of the full zip.
   * @return generated XSD bytes, either as one schema or as a ZIP archive
   */
  public byte[] generateXsdOutput(Model model, String filenameBase,
      Boolean returnSingleXsd) throws Exception {

    // Create a temp directory for the results. Dir name includes a unique ID num.
    Path tempDir = FileUtils.createTempDir("transform-output");
    try {
      // Create a new subdirectory with a clean name (the model input file name)
      Path xsdDir = FileUtils.createDir(FileUtils.path(tempDir.toString() + "/" + filenameBase));

      // Create a new CMF Tool Model Writer
      ModelToXSDModel modelToXsdModel = new ModelToXSDModel(model);

      // Transform the CMF file to XSDs and write to the new directory above
      modelToXsdModel.writeModelXSD(xsdDir.toFile());

      // Preserve the API's established extension-schema output contract.
      applyXsdOutputPolicy(xsdDir);

      byte[] bytes;

      if (returnSingleXsd == true) {
        // Get an individual XSD file
        Path path = FileUtils.path(xsdDir + "/" + filenameBase + ".xsd");
        String xsd = FileUtils.getFileText(path);
        bytes = xsd.getBytes(StandardCharsets.UTF_8);
      }
      else {
        // Zip the XSD directory to a new zip file under the temp directory
        String zipFilePathString = String.format("%s/%s.zip", tempDir.toString(), filenameBase);
        File zipFile = FileUtils.file(zipFilePathString);
        ZipUtils.zip(xsdDir.toFile(), zipFilePathString);
        bytes = Files.readAllBytes(zipFile.toPath());
      }

      return bytes;
    }
    finally {
      FileUtils.deleteTempDirQuietly(tempDir);
    }

  }

  /**
   * Applies the API's established XSD output policy after CMFTool generation.
   *
   * <p>CMFTool now emits valid, complete XSD documents. The API retains only the historical
   * conversion of reference-schema targets to extension-schema targets for this endpoint.
   *
   * @param xsdDir generated XSD directory
   */
  private void applyXsdOutputPolicy(Path xsdDir) throws Exception {

    // Get paths to all of the XSDs
    List<Path> xsdPaths = FileUtils.getFilePathsFromDirWithExtension(xsdDir, "xsd");

    for (Path xsdPath : xsdPaths) {
      String xsd = FileUtils.getFileText(xsdPath);
      String normalized = xsd.replace("/#ReferenceSchemaDocument", "/#ExtensionSchemaDocument");
      if (!normalized.equals(xsd)) {
        FileUtils.saveFile(xsdPath, normalized.getBytes(StandardCharsets.UTF_8));
      }
    }

  }


  /**
   * Get the output filename with extension based on the kind of transformation
   * and the original filename.
   */
  public String getOutputFilename(TransformTo to, String filenameBase, String inputExtension)
      throws Exception {

    String normalizedExtension = inputExtension.toLowerCase(Locale.ROOT);

    switch (to) {
      case cmf:
        return filenameBase + ".cmf.xml";
      case rdf:
        return filenameBase + ".ttl";
      case xsd:
        return filenameBase + (normalizedExtension.equals("xsd") ? ".xsd" : ".zip");
      case json_schema:
        return filenameBase + ".schema.json";
      default:
        throw new Exception("Unknown transformation format");
    }

  }

  /**
   * Get the content media type for the response based on the kind of transformation.
   */
  public MediaType getOutputMediaType(TransformTo to, String inputExtension)
      throws Exception {

    String normalizedExtension = inputExtension.toLowerCase(Locale.ROOT);

    switch (to) {
      case cmf:
        return MediaType.APPLICATION_XML;
      case json_schema:
        return MediaType.APPLICATION_JSON;
      case rdf:
        return MediaType.TEXT_PLAIN;
      case xsd:
        return normalizedExtension.equals("xsd")
          ? MediaType.APPLICATION_XML
          : MediaType.valueOf("application/zip");
      default:
        throw new Exception("Unknown transformation format");
    }

  }

}
