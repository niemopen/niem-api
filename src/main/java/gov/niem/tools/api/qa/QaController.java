package gov.niem.tools.api.qa;

import gov.niem.tools.api.core.utils.AppUtils;
import gov.niem.tools.api.core.utils.CsvUtils;
import gov.niem.tools.api.core.utils.ResponseUtils;
import gov.niem.tools.api.validation.TestReport;
import gov.niem.tools.api.validation.TestReport.ResultsFormat;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for read-only model QA.
 */
@RestController
@RequestMapping("/qa")
@Tag(name = "QA", description = "Run read-only quality checks against model content.")
@ApiResponse(responseCode = "400", description = "Bad Request", content = @Content)
public class QaController {

  private final QaService qaService;

  public QaController(QaService qaService) {
    this.qaService = qaService;
  }

  /**
   * Return the catalog of available QA rules.
   */
  @GetMapping("rules")
  @Operation(summary = "List available model QA rules")
  @ApiResponse(responseCode = "200", description = "QA rule catalog", content = @Content(
      mediaType = MediaType.APPLICATION_JSON_VALUE,
      array = @ArraySchema(schema = @Schema(implementation = QaRuleMetadata.class))))
  public List<QaRuleMetadata> getRules() {
    return this.qaService.catalog();
  }

  /**
   * Run model QA rules over a user-facing scope.
   *
   * @param request QA scope and optional rule IDs
   * @param mediaType Report format
   */
  @PostMapping(value = "runs", consumes = MediaType.APPLICATION_JSON_VALUE)
  @ApiResponse(responseCode = "200", description = "QA report", content = {
    @Content(mediaType = MediaType.APPLICATION_JSON_VALUE),
    @Content(mediaType = "text/csv")
  })
  public Object run(@RequestBody QaRequest request,
      @RequestParam(required = false, defaultValue = "json") ResultsFormat mediaType)
      throws Exception {
    TestReport report = this.qaService.run(request);
    if (mediaType == ResultsFormat.csv) {
      String[] columns = {"testId", "status", "prefix", "entity", "entityCategory",
        "message", "comment", "problemValue"};
      String csv = CsvUtils.toString(report.getTestResults().toArray(), columns);
      String filename = String.format("qa-report-%s.csv", AppUtils.getTimestamp());
      return ResponseUtils.getResponseFileCsv(csv, filename);
    }
    return report;
  }

}
