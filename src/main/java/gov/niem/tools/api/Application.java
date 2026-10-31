package gov.niem.tools.api;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * Commonly used functionality for NIEM supported tools.
 */
@SpringBootApplication
@EnableJpaRepositories
public class Application {

  /**
   * Runs the REST API and backend.
   */
  public static void main(String[] args) {
    SpringApplication.run(Application.class, args);
  }

  /**
   * Set basic OpenAPI information for the project.
   * This setup allows the version to be injected from build.gradle.
   *
   * @return - An OpenAPI object configured with NIEM API defaults.
   */
  @Bean
  public OpenAPI customOpenApi(
      @Value("${app.baseUrl}") String baseUrl,
      @Value("${app.draft}") String draft) {
    String description = "Community support for common NIEM tool functionality to browse and search the model, build and migrate subsets, and check conformance";

    return new OpenAPI()
        .info(
            new Info()
                .title("NIEM API 2.0")
                .description(description)
                .version(draft)
                .contact(
                    new Contact()
                        .name("NIEMOpen")
                        .url("https://niemopen.org")))
        .addServersItem(
            new Server()
                .url(baseUrl)
                .description("Configured public API server"));
  }

}
