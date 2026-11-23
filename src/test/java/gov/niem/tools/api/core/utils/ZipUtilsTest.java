
package gov.niem.tools.api.core.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.model.FileHeader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Verifies bounded and contained ZIP extraction.
 */
public class ZipUtilsTest {

  private static final long ONE_MEGABYTE = 1024L * 1024L;

  @TempDir
  Path tempDir;

  @Test
  public void extractsNormalArchiveAndRemovesStagingDirectory() throws Exception {
    Path zipPath = tempDir.resolve("input.zip");
    writeZip(zipPath, "nested/model.txt", "baseline");
    Path outputDir = tempDir.resolve("output");

    ZipUtils.unzip(zipPath, outputDir);

    assertEquals("baseline", Files.readString(outputDir.resolve("nested/model.txt")));
    try (var paths = Files.list(outputDir)) {
      assertFalse(paths.anyMatch(path -> path.getFileName().toString()
          .startsWith(".zip-extract-")));
    }
  }

  @Test
  public void rejectsUnsafeArchiveEntryBeforeExtraction() throws Exception {
    Path zipPath = tempDir.resolve("unsafe.zip");
    writeZip(zipPath, "../outside.txt", "unsafe");
    Path outputDir = tempDir.resolve("output");

    assertThrows(ZipException.class, () -> ZipUtils.unzip(zipPath, outputDir));
    assertFalse(Files.exists(tempDir.resolve("outside.txt")));
  }

  @Test
  public void rejectsEntryThatExceedsUncompressedLimit() {
    FileHeader fileHeader = new FileHeader();
    fileHeader.setFileName("large.bin");
    fileHeader.setCompressedSize(1);
    fileHeader.setUncompressedSize(256L * ONE_MEGABYTE + 1);

    assertThrows(IOException.class,
        () -> ZipUtils.validateEntries(List.of(fileHeader), tempDir));
  }

  @Test
  public void rejectsArchiveThatExceedsEntryCountLimit() {
    FileHeader fileHeader = new FileHeader();
    fileHeader.setFileName("entry.txt");
    fileHeader.setCompressedSize(1);
    fileHeader.setUncompressedSize(1);

    List<FileHeader> fileHeaders = java.util.stream.IntStream.range(0, 10_001)
        .mapToObj(index -> fileHeader)
        .toList();

    assertThrows(IOException.class,
        () -> ZipUtils.validateEntries(fileHeaders, tempDir));
  }

  /**
   * Writes a small archive fixture for extraction tests.
   */
  private void writeZip(Path zipPath, String entryName, String contents) throws IOException {
    try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(zipPath))) {
      output.putNextEntry(new ZipEntry(entryName));
      output.write(contents.getBytes(StandardCharsets.UTF_8));
      output.closeEntry();
    }
  }
}
