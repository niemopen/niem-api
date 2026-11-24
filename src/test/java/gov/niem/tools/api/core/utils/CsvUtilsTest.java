
package gov.niem.tools.api.core.utils;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Verifies stable CSV report output for empty and populated result sets.
 */
public class CsvUtilsTest {

  @TempDir
  Path tempDir;

  @Test
  public void savesEmptyReportWithResultHeaders() throws Exception {
    Path report = tempDir.resolve("empty-report.csv");

    CsvUtils.save(report.toFile(), new Object[0]);

    String csv = Files.readString(report);
    assertTrue(csv.startsWith("testId,status,entity,entityCategory,message,location,comment"));
  }

  @Test
  public void savesPopulatedReportWithDynamicHeaders() throws Exception {
    Path report = tempDir.resolve("report.csv");
    Object[] data = {new ReportRow("passed", "Model")};

    CsvUtils.save(report.toFile(), data);

    String csv = Files.readString(report);
    assertTrue(csv.startsWith("status,entity\n"));
    assertTrue(csv.contains("passed,Model"));
  }

  @Test
  public void retainsFieldsThatAppearAfterTheFirstReportRow() throws Exception {
    Path report = tempDir.resolve("heterogeneous-report.csv");
    Object[] data = {
      new FirstReportRow("passed"),
      new LaterReportRow("warning", "Model")
    };

    CsvUtils.save(report.toFile(), data);

    String csv = Files.readString(report);
    assertTrue(csv.startsWith("status,entity\n"));
    assertTrue(csv.contains("passed,\n"));
    assertTrue(csv.contains("warning,Model\n"));
  }

  /**
   * Minimal report row used to verify dynamic CSV serialization.
   */
  private record ReportRow(String status, String entity) {
  }

  /**
   * Minimal first row without the field introduced by a later row.
   */
  private record FirstReportRow(String status) {
  }

  /**
   * Minimal later row with an additional CSV field.
   */
  private record LaterReportRow(String status, String entity) {
  }
}
