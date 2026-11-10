
package gov.niem.tools.api.admin;

import gov.niem.tools.api.Application;
import gov.niem.tools.api.db.type.TypeEditBatchResult;
import gov.niem.tools.api.db.type.TypeEditRequest;
import gov.niem.tools.api.db.type.TypeEditService;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Explicit administrative harness for controlled type patches.
 *
 * <p>This class is not a controller and is not the application's configured main class. It starts
 * a non-web context, performs one preview or apply operation, prints the result, and exits.
 */
public final class TypeEditTool {

  /**
   * Prevents construction of the command-line entry point.
   */
  private TypeEditTool() {
  }

  /**
   * Runs one type edit request from a JSON file.
   *
   * @param args command-line arguments
   * @throws Exception when the request or database operation fails
   */
  public static void main(String[] args) throws Exception {
    Arguments arguments = Arguments.parse(args);
    Map<String, Object> properties = new HashMap<>();
    // An administrative edit should not rebuild the production search index as a side effect
    properties.put("app.search.index-on-startup", "false");
    // Run once and exit instead of starting an HTTP server
    properties.put("spring.main.web-application-type", "none");
    // The non-web harness does not need deployment URLs or browser origins.
    properties.put("app.baseUrl", "http://localhost:8080/v2");
    properties.put("app.cors.allowed-origins", "http://localhost");

    try (ConfigurableApplicationContext context = new SpringApplicationBuilder(Application.class)
        .web(WebApplicationType.NONE)
        .profiles(arguments.profile())
        .properties(properties)
        .run(
            "--app.baseUrl=http://localhost:8080/v2",
            "--app.cors.allowed-origins=http://localhost",
            "--app.search.index-on-startup=false",
            "--spring.main.web-application-type=none")) {
      ObjectMapper mapper = context.getBean("objectMapper", ObjectMapper.class);
      JsonNode document = mapper.readTree(arguments.request().toFile());
      // Accept one request or a batch while keeping the execution path explicit.
      boolean batch = document.isArray();
      List<TypeEditRequest> requests = batch
          ? mapper.convertValue(document, mapper.getTypeFactory().constructCollectionType(
              List.class, TypeEditRequest.class))
          : List.of(mapper.treeToValue(document, TypeEditRequest.class));
      TypeEditService service = context.getBean(TypeEditService.class);
      Object result = arguments.apply()
          ? (batch ? service.applyAll(requests) : service.apply(requests.get(0)))
          : (batch ? service.previewAll(requests) : service.preview(requests.get(0)));
      if (result instanceof TypeEditBatchResult batchResult) {
        // A batch preview reports every invalid entry so the repair file can be corrected at once.
        System.out.printf("Dry run: %d requested, %d valid, %d errors%n",
            batchResult.requested(), batchResult.results().size(), batchResult.errors().size());
        for (var error : batchResult.errors()) {
          System.out.printf("ERROR %d: %s: %s%n", error.index() + 1, error.target(),
              error.message());
        }
        if (!batchResult.errors().isEmpty()) {
          throw new IllegalStateException(String.format("Dry run found %d invalid request(s)",
              batchResult.errors().size()));
        }
      }
      else {
        System.out.println(mapper.writeValueAsString(result));
      }
    }
  }

  private record Arguments(String profile, Path request, boolean apply) {

    /**
     * Parse and require explicit target confirmation before starting Spring.
     */
    private static Arguments parse(String[] args) {
      String profile = null;
      String confirmTarget = null;
      Path request = null;
      boolean apply = false;
      for (String argument : args) {
        if (argument.startsWith("--profile=")) {
          profile = argument.substring("--profile=".length());
        }
        else if (argument.startsWith("--confirm-target=")) {
          confirmTarget = argument.substring("--confirm-target=".length());
        }
        else if (argument.startsWith("--request=")) {
          request = Path.of(argument.substring("--request=".length()));
        }
        else if ("--apply".equals(argument)) {
          apply = true;
        }
        else {
          throw new IllegalArgumentException("Unknown type edit argument: " + argument);
        }
      }
      if (!SetOfProfiles.contains(profile)) {
        throw new IllegalArgumentException("--profile must be one of dev, staging, or prod");
      }
      if (!profile.equals(confirmTarget)) {
        // Requiring the same value twice prevents an accidental edit against another profile.
        throw new IllegalArgumentException("--confirm-target must match --profile");
      }
      if (request == null) {
        throw new IllegalArgumentException("--request is required");
      }
      return new Arguments(profile, request, apply);
    }
  }

  private static final class SetOfProfiles {

    /**
     * Limit the harness to the three documented deployment targets.
     */
    private static boolean contains(String profile) {
      return "dev".equals(profile) || "staging".equals(profile) || "prod".equals(profile);
    }

  }

}
