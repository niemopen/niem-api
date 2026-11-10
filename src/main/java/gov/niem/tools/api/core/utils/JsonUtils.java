package gov.niem.tools.api.core.utils;

import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * JSON-related utility functions.
 */
public class JsonUtils {

  private static final XmlMapper XML_MAPPER = new XmlMapper();

  /**
   * Converts an XML string to a JSON tree.
   *
   * @param xml XML content
   * @return JSON tree representing the XML content
   * @throws Exception if the XML cannot be parsed
   */
  public static JsonNode xmlToJson(String xml) throws Exception {
    return XML_MAPPER.readTree(xml);
  }

  /**
   * Write object to JSON file.
   *
   * @param object object to serialize
   * @param path directory in which to write the file
   * @param filenameBase Filename without the .json extension
   * @return the written file
   * @throws Exception if the file cannot be written
   */
  public static File saveObjectAsJson(Object object, Path path, String filenameBase)
      throws Exception {
    ObjectMapper mapper = new ObjectMapper();
    ObjectWriter writer = mapper.writer(new DefaultPrettyPrinter());
    File file = Paths.get(String.format("%s/%s.json", path, filenameBase)).toFile();
    writer.writeValue(file, object);
    return file;
  }

  /**
   * Serialize an object as JSON.
   *
   * @param data object to serialize
   * @return serialized JSON
   * @throws Exception if serialization fails
   */
  public static String toString(Object data) throws Exception {
    ObjectMapper objectMapper = new ObjectMapper();
    return objectMapper.writeValueAsString(data);
  }

}
