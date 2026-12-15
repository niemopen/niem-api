package gov.niem.tools.api.core.utils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.UnzipParameters;

/**
 * Zipfile-related utility functions.
 */
public class ZipUtils {

  private static final int MAX_ENTRY_COUNT = 10_000;
  private static final long MAX_COMPRESSED_BYTES = 256L * 1024L * 1024L;
  private static final long MAX_UNCOMPRESSED_BYTES = 1024L * 1024L * 1024L;
  private static final long MAX_ENTRY_UNCOMPRESSED_BYTES = 256L * 1024L * 1024L;

  /**
   * Returns a byte array for a zipfile of the given list of files.
   */
  public static byte[] zip(List<File> files) throws Exception {
    // Set up temp zip file
    File file = FileUtils.createTempFile("migration", ".zip");
    ZipFile zipFile = new ZipFile(file);
    boolean closed = false;
    try {
      zipFile.addFiles(files);
      zipFile.close();
      closed = true;

      // Convert the closed archive to bytes before removing the temporary file.
      return Files.readAllBytes(zipFile.getFile().toPath());
    }
    finally {
      if (!closed) {
        try {
          zipFile.close();
        }
        catch (Exception ignored) {
          // Preserve the original archive or read failure.
        }
      }
      FileUtils.deleteTempFileQuietly(file.toPath());
    }
  }

  /**
   * Zips the contents of the given source directory to the specified path.
   */
  public static void zip(File sourceDir, String zipFilePathString)
      throws ZipException, IOException {
    Path zipPath = Path.of(zipFilePathString);
    try (ZipFile zipFile = new ZipFile(zipFilePathString)) {
      zipFile.addFolder(sourceDir);
    }
    catch (IOException | RuntimeException exception) {
      try {
        Files.deleteIfExists(zipPath);
      }
      catch (IOException cleanupException) {
        exception.addSuppressed(cleanupException);
      }
      throw exception;
    }
  }

  /**
   * Adds a file to the given zip file.
   */
  public static ZipFile zip(String zipFilePathString, List<File> files)
      throws ZipException, IOException {
    ZipFile zipFile = new ZipFile(zipFilePathString);
    zipFile.addFiles(files);
    return zipFile;
  }

  /**
   * Unzips the zip file at the given path to a temporary folder.
   *
   * @return - Path to the temporary folder where the files have been extracted.
   */
  public static Path unzip(Path zipPath) throws IOException {
    Path outputDir = FileUtils.createTempDir("unzip");
    try {
      return ZipUtils.unzip(zipPath, outputDir);
    }
    catch (IOException exception) {
      FileUtils.deleteTempDirQuietly(outputDir);
      throw exception;
    }
  }

  /**
   * Unzips the zip file at the given path to a temporary folder.
   *
   * @return - Path to the temporary folder where the files have been extracted.
   */
  public static Path unzip(Path zipPath, Path outputDir) throws IOException {
    try (ZipFile zipFile = new ZipFile(zipPath.toFile())) {
      Path destination = outputDir.toAbsolutePath().normalize();
      Files.createDirectories(destination);
      Path realDestination = destination.toRealPath();
      Path stagingDir = Files.createTempDirectory(realDestination, ".zip-extract-");

      try {
        List<FileHeader> fileHeaders = zipFile.getFileHeaders();
        validateEntries(fileHeaders, stagingDir);

        UnzipParameters parameters = new UnzipParameters();
        parameters.setExtractSymbolicLinks(false);
        zipFile.extractAll(stagingDir.toString(), parameters);
        moveExtractedContents(stagingDir, realDestination);
        return outputDir;
      }
      finally {
        deleteRecursively(stagingDir);
      }
    }
  }

  /**
   * Validates archive metadata before any archive contents are extracted.
   *
   * @param fileHeaders archive entries
   * @param extractionRoot canonical staging directory
   * @throws IOException when an archive exceeds a limit or contains an unsafe path
   */
  static void validateEntries(List<FileHeader> fileHeaders, Path extractionRoot)
      throws IOException {
    if (fileHeaders.size() > MAX_ENTRY_COUNT) {
      throw new ZipException("ZIP archive contains too many entries");
    }

    long compressedBytes = 0;
    long uncompressedBytes = 0;
    Set<Path> entryPaths = new HashSet<>();
    for (FileHeader fileHeader : fileHeaders) {
      long compressedSize = fileHeader.getCompressedSize();
      long uncompressedSize = fileHeader.getUncompressedSize();
      if (compressedSize < 0 || uncompressedSize < 0) {
        throw new ZipException("ZIP archive contains an entry with an invalid size");
      }
      if (uncompressedSize > MAX_ENTRY_UNCOMPRESSED_BYTES) {
        throw new ZipException("ZIP archive entry exceeds the uncompressed size limit");
      }
      compressedBytes = addWithinLimit(compressedBytes, compressedSize, MAX_COMPRESSED_BYTES,
          "ZIP archive exceeds the compressed size limit");
      uncompressedBytes = addWithinLimit(uncompressedBytes, uncompressedSize,
          MAX_UNCOMPRESSED_BYTES, "ZIP archive exceeds the uncompressed size limit");

      String entryName = fileHeader.getFileName();
      if (entryName == null || entryName.isBlank()) {
        throw new ZipException("ZIP archive contains an entry without a name");
      }
      Path entryPath = extractionRoot.resolve(entryName.replace('\\', '/')).normalize();
      if (!entryPath.startsWith(extractionRoot)) {
        throw new ZipException("ZIP archive contains an unsafe entry path: " + entryName);
      }
      if (!entryPaths.add(entryPath)) {
        throw new ZipException("ZIP archive contains duplicate entry path: " + entryName);
      }
    }
  }

  /**
   * Adds an archive size while rejecting overflow and the configured limit.
   */
  private static long addWithinLimit(long current, long addition, long limit, String message)
      throws ZipException {
    if (addition > limit - current) {
      throw new ZipException(message);
    }
    return current + addition;
  }

  /**
   * Moves validated extracted contents from staging into the caller's destination.
   */
  private static void moveExtractedContents(Path stagingDir, Path destination) throws IOException {
    List<Path> movedPaths = new ArrayList<>();
    try (var paths = Files.walk(stagingDir)) {
      List<Path> directories = paths.filter(path -> !path.equals(stagingDir))
          .filter(Files::isDirectory).toList();
      for (Path path : directories) {
        Path target = destination.resolve(stagingDir.relativize(path));
        ensureContainedTarget(target, destination);
        Files.createDirectories(target);
      }
    }

    try (var paths = Files.walk(stagingDir)) {
      for (Path path : paths.filter(path -> !path.equals(stagingDir))
          .filter(path -> !Files.isDirectory(path)).toList()) {
        Path target = destination.resolve(stagingDir.relativize(path));
        ensureContainedTarget(target, destination);
        Files.createDirectories(target.getParent());
        ensureContainedTarget(target, destination);
        Files.move(path, target, StandardCopyOption.REPLACE_EXISTING);
        movedPaths.add(target);
      }
    }
    catch (IOException exception) {
      for (Path movedPath : movedPaths) {
        Files.deleteIfExists(movedPath);
      }
      throw exception;
    }
  }

  /**
   * Ensures existing destination links cannot redirect an extracted file outside the destination.
   */
  private static void ensureContainedTarget(Path target, Path destination) throws IOException {
    Path existingPath = target;
    while (existingPath != null && !Files.exists(existingPath)) {
      existingPath = existingPath.getParent();
    }
    if (existingPath != null && !existingPath.toRealPath().startsWith(destination)) {
      throw new ZipException("ZIP extraction target escapes the destination directory");
    }
  }

  /**
   * Deletes a staging tree after extraction succeeds or fails.
   */
  private static void deleteRecursively(Path path) throws IOException {
    if (path == null || !Files.exists(path)) {
      return;
    }
    try (var paths = Files.walk(path)) {
      for (Path child : paths.sorted(Comparator.reverseOrder()).toList()) {
        Files.deleteIfExists(child);
      }
    }
  }

}
