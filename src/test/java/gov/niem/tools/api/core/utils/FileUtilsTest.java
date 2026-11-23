
package gov.niem.tools.api.core.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

/**
 * Verifies safe handling of uploaded filenames and destination paths.
 */
public class FileUtilsTest {

  @TempDir
  Path tempDir;

  @Test
  public void stripsClientPathsAndControlCharacters() {
    MockMultipartFile multipartFile = new MockMultipartFile(
        "file", "..\\outside/\r\n-baseline.cmf.xml", "application/xml", new byte[0]);

    assertEquals("__-baseline.cmf.xml", FileUtils.getFilename(multipartFile));
  }

  @Test
  public void usesFallbackForMissingOrBlankFilename() {
    MockMultipartFile missingFilename = new MockMultipartFile(
        "file", null, "application/octet-stream", new byte[0]);
    MockMultipartFile blankFilename = new MockMultipartFile(
        "file", "   ", "application/octet-stream", new byte[0]);

    assertEquals("file", FileUtils.getFilename(missingFilename));
    assertEquals("file", FileUtils.getFilename(blankFilename));
  }

  @Test
  public void savesUploadWithinDestinationDirectory() throws Exception {
    Path destination = Files.createDirectory(tempDir.resolve("uploads"));
    MockMultipartFile multipartFile = new MockMultipartFile(
        "file", "../outside.txt", "text/plain", "baseline".getBytes());

    Path saved = FileUtils.saveFile(multipartFile, destination);

    assertEquals(destination.toAbsolutePath().normalize(), saved.getParent());
    assertEquals("outside.txt", saved.getFileName().toString());
    assertEquals("baseline", Files.readString(saved));
    assertFalse(Files.exists(tempDir.resolve("outside.txt")));
    assertTrue(saved.startsWith(destination.toAbsolutePath().normalize()));
  }

}
