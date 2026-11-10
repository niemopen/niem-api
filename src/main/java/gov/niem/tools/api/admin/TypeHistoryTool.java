
package gov.niem.tools.api.admin;

import gov.niem.tools.api.Application;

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
 * Non-web administrative harness for reading persisted Type history.
 */
public final class TypeHistoryTool {

  /**
   * Prevents construction of the command-line entry point.
   */
  private TypeHistoryTool() {
  }

  /**
   * Reads one or more type history requests and prints Envers results.
   *
   * @param args command-line arguments
   * @throws Exception when the request or database query fails
   */
  public static void main(String[] args) throws Exception {
    Arguments arguments = Arguments.parse(args);
    Map<String, Object> properties = new HashMap<>();
    properties.put("app.search.index-on-startup", "false");
    properties.put("spring.main.web-application-type", "none");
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
      // Support the same single-request and batch formats as the type-edit harness.
      boolean batch = document.isArray();
      List<TypeHistoryRequest> requests = batch
          ? mapper.convertValue(document, mapper.getTypeFactory().constructCollectionType(
              List.class, TypeHistoryRequest.class))
          : List.of(mapper.treeToValue(document, TypeHistoryRequest.class));
      TypeHistoryService service = context.getBean(TypeHistoryService.class);
      Object result = batch
          ? service.historyAll(requests)
          : service.history(requests.get(0));
      System.out.println(mapper.writeValueAsString(result));
    }
  }

  private record Arguments(String profile, Path request) {

    /**
     * Parse the required profile and request path before starting the application context.
     */
    private static Arguments parse(String[] args) {
      String profile = null;
      Path request = null;
      for (String argument : args) {
        if (argument.startsWith("--profile=")) {
          profile = argument.substring("--profile=".length());
        }
        else if (argument.startsWith("--request=")) {
          request = Path.of(argument.substring("--request=".length()));
        }
        else {
          throw new IllegalArgumentException("Unknown type history argument: " + argument);
        }
      }
      if (!SetOfProfiles.contains(profile)) {
        throw new IllegalArgumentException("--profile must be one of dev, staging, or prod");
      }
      if (request == null) {
        throw new IllegalArgumentException("--request is required");
      }
      return new Arguments(profile, request);
    }
  }

  private static final class SetOfProfiles {

    /**
     * Limit history queries to the deployment profiles supported by the harness.
     */
    private static boolean contains(String profile) {
      return "dev".equals(profile) || "staging".equals(profile) || "prod".equals(profile);
    }

  }

}
