
package gov.niem.tools.api.core.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;

/**
 * Verifies that configured browser origins can read API responses.
 */
public class CorsConfigTest {

  /**
   * Checks the local, staging, and production origin configurations.
   */
  @ParameterizedTest
  @CsvSource({
      "http://localhost:8080/v2, http://localhost:3000",
      "https://staging.example.test/v2, https://staging.example.test",
      "https://api.niemopen.org/v2, https://toolbox.niemopen.org"
  })
  public void configuredOriginIsAllowed(String baseUrl, String origin) {
    Config config = new Config(
        baseUrl,
        "draft",
        "1.0",
        "https://example.com/cmf",
        "tool",
        origin);
    TestCorsRegistry registry = new TestCorsRegistry();

    config.corsConfigurer().addCorsMappings(registry);

    CorsConfiguration cors = registry.configurations().get("/**");
    assertNotNull(cors);
    assertEquals(origin, cors.checkOrigin(origin));
    assertNull(cors.checkOrigin("https://unauthorized.example"));
    assertTrue(cors.getExposedHeaders().contains("X-Page-Next"));
    assertTrue(cors.getExposedHeaders().contains("X-NIEM-Cache-Context"));
    assertTrue(cors.getExposedHeaders().contains("Cache-Control"));
    assertTrue(cors.getExposedHeaders().contains("ETag"));
    assertTrue(cors.getExposedHeaders().contains("Last-Modified"));
  }

  private static class TestCorsRegistry extends CorsRegistry {

    private Map<String, CorsConfiguration> configurations() {
      return this.getCorsConfigurations();
    }
  }
}
