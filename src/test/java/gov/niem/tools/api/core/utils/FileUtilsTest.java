
package gov.niem.tools.api.core.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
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

  @Test
  public void quietlyDeletesTemporaryFilesAndDirectories() throws Exception {
    Path temporaryFile = FileUtils.createTempFilePath("cleanup-test", "txt");
    Path temporaryDirectory = FileUtils.createTempDir("cleanup-test");
    Files.writeString(temporaryFile, "temporary");
    Files.writeString(temporaryDirectory.resolve("nested.txt"), "temporary");

    FileUtils.deleteTempFileQuietly(temporaryFile);
    FileUtils.deleteTempDirQuietly(temporaryDirectory);

    assertFalse(Files.exists(temporaryFile));
    assertFalse(Files.exists(temporaryDirectory));
  }

  @Test
  public void quietlyIgnoresMissingTemporaryPaths() throws IOException {
    FileUtils.deleteTempFileQuietly(tempDir.resolve("missing.txt"));
    FileUtils.deleteTempDirQuietly(tempDir.resolve("missing-directory"));
  }

  @Test
  public void doesNotTreatMarkerInParentPathAsTemporaryOwnership() throws Exception {
    Path markerParent = Files.createDirectory(tempDir.resolve("parent-niem-api-tmp-marker"));
    Path ordinaryFile = Files.writeString(markerParent.resolve("ordinary.txt"), "content");
    Path ordinaryDirectory = Files.createDirectory(markerParent.resolve("ordinary-directory"));
    Path moveTarget = tempDir.resolve("move-target.txt");
    Path directoryMoveTarget = tempDir.resolve("directory-move-target");

    FileUtils.deleteTempFile(ordinaryFile);
    FileUtils.deleteTempDir(ordinaryDirectory);
    FileUtils.moveTempFile(ordinaryFile.toFile(), moveTarget.toFile());
    FileUtils.moveTempDir(ordinaryDirectory.toFile(), directoryMoveTarget.toFile());

    assertTrue(Files.exists(ordinaryFile));
    assertTrue(Files.exists(ordinaryDirectory));
    assertFalse(Files.exists(moveTarget));
    assertFalse(Files.exists(directoryMoveTarget));
  }

  @Test
  public void findsMatchingFilenamesInNestedDirectories() throws Exception {
    Path nestedDirectory = Files.createDirectories(tempDir.resolve("schemas/nested"));
    Path matchingFile = Files.createFile(nestedDirectory.resolve("xml-catalog.xml"));
    Files.createFile(nestedDirectory.resolve("other.xml"));

    assertEquals(List.of(matchingFile),
        FileUtils.getFilePathsFromDirWithFilename(tempDir, "xml-catalog.xml"));
  }

  @Test
  public void normalizesTemporaryFileExtensionSeparators() throws Exception {
    Path dottedExtension = FileUtils.createTempFilePath("extension-test", ".zip");
    Path plainExtension = FileUtils.createTempFilePath("extension-test", "txt");

    assertTrue(dottedExtension.getFileName().toString().endsWith(".zip"));
    assertTrue(plainExtension.getFileName().toString().endsWith(".txt"));
    assertFalse(dottedExtension.getFileName().toString().endsWith("..zip"));

    FileUtils.deleteTempFileQuietly(dottedExtension);
    FileUtils.deleteTempFileQuietly(plainExtension);
  }

  @Test
  public void matchesFileExtensionsWithOrWithoutLeadingDots() throws Exception {
    Path schemaDirectory = Files.createDirectory(tempDir.resolve("schemas"));
    Path matchingSchema = Files.createFile(schemaDirectory.resolve("model.xsd"));
    Path uppercaseSchema = Files.createFile(schemaDirectory.resolve("UPPERCASE.XSD"));
    Files.createFile(schemaDirectory.resolve("model.txt"));
    Files.createFile(schemaDirectory.resolve("schemaxsd"));

    assertEquals(List.of(matchingSchema, uppercaseSchema),
        FileUtils.getFilePathsFromDirWithExtension(tempDir, "xsd"));
    assertEquals(List.of(matchingSchema, uppercaseSchema),
        FileUtils.getFilePathsFromDirWithExtension(tempDir, ".xsd"));
  }

  @Test
  public void normalizesCaseForExtensionsAndCompoundNames() {
    assertEquals("xsd", FileUtils.getFileExtension("model.XSD"));
    assertEquals("cmf.xml", FileUtils.getFileExtension("model.CMF.XML"));
    assertEquals("model", FileUtils.getFilenameBase("model.CMF.XML"));
  }

  @Test
  public void comparesUtf8FilesAndDiscoversRecursivePaths() throws Exception {
    Path first = Files.writeString(tempDir.resolve("first.txt"), "café — 日本語");
    Path matching = Files.writeString(tempDir.resolve("matching.txt"), "café — 日本語");
    Path different = Files.writeString(tempDir.resolve("different.txt"), "different");
    Path nested = Files.createDirectories(tempDir.resolve("nested"));
    Path nestedFile = Files.writeString(nested.resolve("nested.txt"), "nested");

    assertTrue(FileUtils.filesMatch(first, matching));
    assertFalse(FileUtils.filesMatch(first, different));
    assertTrue(FileUtils.getPathsFromDir(tempDir).contains(nestedFile));
  }

  @Test
  public void removesNewFileWhenByteWritingFails() {
    Path output = tempDir.resolve("failed-write.bin");

    assertThrows(Exception.class, () -> FileUtils.createFile(output.toString(), null));

    assertFalse(Files.exists(output));
  }

}
