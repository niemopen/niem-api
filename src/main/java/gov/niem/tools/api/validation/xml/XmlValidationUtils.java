package gov.niem.tools.api.validation.xml;

import gov.niem.tools.api.validation.base.ValidationUtils;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * XML validation-related utility functions.
 */
public class XmlValidationUtils extends ValidationUtils {

  private static final String regex = TEMP_DIR_BASE + TEMP_DIR_PREFIX + "-\\d*/(.*)";
  private static final Pattern pattern = Pattern.compile(regex);

  /**
   * Normalizes the given path, removes the temporary directory from the path if present
   * and cleans up the results.
   */
  public static String getRelativePath(String pathString) throws IOException {

    String relativePath = pathString.replace("%20", " ");
    if (relativePath.startsWith("file:")) {
      try {
        relativePath = Path.of(URI.create(relativePath)).toString();
      }
      catch (IllegalArgumentException exception) {
        relativePath = relativePath.replaceFirst("^file:/+", "/");
      }
    }

    relativePath = relativePath.replaceAll("\\\\", "/");
    if (relativePath.matches("^/[A-Za-z]:/.*")) {
      relativePath = relativePath.substring(1);
    }

    Matcher matcher = pattern.matcher(relativePath);
    if (matcher.find()) {
      relativePath = matcher.group(1);
    }

    return relativePath;
  }

}
