
package gov.niem.tools.api.core.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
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
  public void packagesFilesAndRemovesTemporaryArchive() throws Exception {
    Path input = tempDir.resolve("model.txt");
    Files.writeString(input, "baseline");
    Set<Path> existingArchives = migrationTemporaryArchives();

    byte[] archive = ZipUtils.zip(List.of(input.toFile()));

    assertFalse(archive.length == 0);
    assertEquals(existingArchives, migrationTemporaryArchives());
  }

  @Test
  public void removesTemporaryArchiveWhenPackagingFails() throws Exception {
    File missingFile = tempDir.resolve("missing.txt").toFile();
    Set<Path> existingArchives = migrationTemporaryArchives();

    assertThrows(Exception.class, () -> ZipUtils.zip(List.of(missingFile)));

    assertEquals(existingArchives, migrationTemporaryArchives());
  }

  @Test
  public void removesPartialArchiveWhenDirectoryPackagingFails() throws Exception {
    Path missingSource = tempDir.resolve("missing-source");
    Path outputArchive = tempDir.resolve("output.zip");

    assertThrows(IOException.class,
        () -> ZipUtils.zip(missingSource.toFile(), outputArchive.toString()));

    assertFalse(Files.exists(outputArchive));
  }

  @Test
  public void rejectsUnsafeArchiveEntryBeforeExtraction() throws Exception {
    Path zipPath = tempDir.resolve("unsafe.zip");
    writeZip(zipPath, "../outside.txt", "unsafe");
    Path outputDir = tempDir.resolve("output");

    assertThrows(ZipException.class, () -> ZipUtils.unzip(zipPath, outputDir));
    assertFalse(Files.exists(tempDir.resolve("outside.txt")));
  }

  /**
   * Rejects Windows-style traversal before extraction normalizes it into a safe-looking path.
   */
  @Test
  public void rejectsBackslashTraversalBeforeExtraction() throws Exception {
    Path zipPath = tempDir.resolve("backslash-unsafe.zip");
    writeZip(zipPath, "..\\outside.txt", "unsafe");
    Path outputDir = tempDir.resolve("output");

    assertThrows(ZipException.class, () -> ZipUtils.unzip(zipPath, outputDir));
    assertFalse(Files.exists(tempDir.resolve("outside.txt")));
  }

  /**
   * Rejects duplicate normalized entry names rather than allowing archive-order overwrites.
   */
  @Test
  public void rejectsDuplicateArchiveEntries() throws Exception {
    Path zipPath = tempDir.resolve("duplicate.zip");
    try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(zipPath))) {
      output.putNextEntry(new ZipEntry("schema.xsd"));
      output.write("first".getBytes(StandardCharsets.UTF_8));
      output.closeEntry();
      output.putNextEntry(new ZipEntry("./schema.xsd"));
      output.write("second".getBytes(StandardCharsets.UTF_8));
      output.closeEntry();
    }

    assertThrows(ZipException.class, () -> ZipUtils.unzip(zipPath, tempDir.resolve("output")));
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

  /**
   * Returns migration ZIP temporary files currently present in the system temporary directory.
   */
  private Set<Path> migrationTemporaryArchives() throws IOException {
    Path temporaryDirectory = Path.of(System.getProperty("java.io.tmpdir"));
    try (var paths = Files.list(temporaryDirectory)) {
      return Set.copyOf(paths
          .filter(path -> path.getFileName().toString().startsWith("niem-api-tmp-migration-"))
          .toList());
    }
  }
}
