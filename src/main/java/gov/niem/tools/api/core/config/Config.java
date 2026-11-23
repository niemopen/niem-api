package gov.niem.tools.api.core.config;

import gov.niem.tools.api.core.cache.ReadOnlyEtagHeaderFilter;
import gov.niem.tools.api.core.security.SpringSecurityAuditorAware;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import com.fasterxml.jackson.datatype.hibernate7.Hibernate7Module;
import java.util.Arrays;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.web.filter.CommonsRequestLoggingFilter;
import org.springframework.web.servlet.config.annotation.ContentNegotiationConfigurer;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Application configuration settings.
 */
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditor")
@EnableTransactionManagement
public class Config {

  // Constant required for use in annotations
  public static final String BASE_URL = "/v2";

  public static String baseUrl;

  public static String draft = "PENDING_BUILD";

  public static String cmfVersion;

  public static String cmfUri;

  public static String cmftoolVersion;

  private final String corsAllowedOrigins;

  @Value("${app.logging.include-request-payload:true}")
  private boolean includeRequestPayload;

  /**
   * Sets configuration fields from the application properties file.
   */
  public Config(
      @Value("${app.baseUrl}") String baseUrl,
      @Value("${app.draft}") String draft,
      @Value("${app.cmf.version}") String cmfVersion,
      @Value("${app.cmf.uri}") String cmfUri,
      @Value("${app.cmftool.version}") String cmftoolVersion,
      @Value("${app.cors.allowed-origins}") String corsAllowedOrigins
  ) {

    Config.baseUrl = normalizeBaseUrl(baseUrl);
    Config.draft = draft;
    Config.cmfVersion = cmfVersion;
    Config.cmfUri = cmfUri;
    Config.cmftoolVersion = cmftoolVersion;
    this.corsAllowedOrigins = corsAllowedOrigins;

  }

  /**
   * Standard supported media types for application responses (JSON, XML).
   */
  public enum AppMediaType {
    json,
    xml
  }

  /**
   * CORS settings and content negotiation configuration.
   */
  @Bean
  public WebMvcConfigurer corsConfigurer() {
    return new WebMvcConfigurer() {
      @Override

      public void addCorsMappings(@NonNull CorsRegistry registry) {
        registry.addMapping("/**")
            .allowedOrigins(getCorsAllowedOrigins())
            .allowedMethods("GET", "POST", "OPTIONS")
            .allowedHeaders("*")
            .exposedHeaders(
                "X-Total-Count",
                "X-Page-Prev",
                "X-Page-First",
                "X-Page-Next",
                "X-Page-Last",
                "Content-Disposition",
                "X-NIEM-Cache-Context",
                "Cache-Control",
                "ETag",
                "Last-Modified",
                "X-Request-ID");
      }

      @Override
      public void configureContentNegotiation(
          @NonNull final ContentNegotiationConfigurer configurer) {
        configurer
            .favorParameter(true)
            .parameterName("mediaType")
            .ignoreAcceptHeader(true)
            .defaultContentType(MediaType.APPLICATION_JSON)
            .mediaType("xml", MediaType.APPLICATION_XML)
            .mediaType("json", MediaType.APPLICATION_JSON)
            .mediaType("text", MediaType.TEXT_PLAIN)
            .mediaType("csv", new MediaType("text", "csv"));
      }
    };
  }

  /**
   * Generates ETags only for read-only GET responses.
   */
  @Bean
  public FilterRegistrationBean<ReadOnlyEtagHeaderFilter> readOnlyEtagHeaderFilter() {
    FilterRegistrationBean<ReadOnlyEtagHeaderFilter> registration =
        new FilterRegistrationBean<>(new ReadOnlyEtagHeaderFilter());
    registration.setName("readOnlyEtagHeaderFilter");
    registration.addUrlPatterns("/*");
    registration.setOrder(Ordered.LOWEST_PRECEDENCE);
    registration.setAsyncSupported(true);
    return registration;
  }

  private String[] getCorsAllowedOrigins() {
    return Arrays.stream(this.corsAllowedOrigins.split(","))
        .map(String::trim)
        .filter(origin -> !origin.isEmpty())
        .toArray(String[]::new);
  }

  private static String normalizeBaseUrl(String baseUrl) {
    if (baseUrl == null || baseUrl.isBlank()) {
      throw new IllegalArgumentException("app.baseUrl must not be blank");
    }
    return baseUrl.replaceFirst("/+$", "");
  }

  /**
   * Enables automatic tracking of users that make database changes.
   */
  @Bean
  public AuditorAware<String> auditor() {
    return new SpringSecurityAuditorAware();
  }

  /**
   * Logs incoming HTTP requests.
   */
  @Bean
  public CommonsRequestLoggingFilter requestLoggingFilter() {
    CommonsRequestLoggingFilter loggingFilter = new CommonsRequestLoggingFilter();
    loggingFilter.setIncludeClientInfo(true);
    loggingFilter.setIncludeQueryString(true);
    loggingFilter.setIncludePayload(this.includeRequestPayload);
    loggingFilter.setMaxPayloadLength(64000);
    return loggingFilter;
  }

  /**
   * Maps database entities to JSON.
   */
  @Bean
  public ObjectMapper objectMapper() {
    ObjectMapper mapper = new ObjectMapper();
    mapper.registerModule(new Hibernate7Module());
    return mapper;
  }

  // /**
  //  * Handles the conversion of HTTP request and response bodies to and from XML.
  //  */
  // @Bean
  // public MappingJackson2XmlHttpMessageConverter mappingJackson2XmlHttpMessageConverter() {
  //   return new MappingJackson2XmlHttpMessageConverter(new Jackson2ObjectMapperBuilder()
  //       .indentOutput(true)
  //       .defaultUseWrapper(false)
  //       // .serializationInclusion(JsonInclude.Include.NON_EMPTY)
  //       // .modulesToInstall(new JaxbAnnotationModule())
  //       .createXmlMapper(true)
  //       .build());
  // }

  /**
   * Maps XML to and from objects.
   */
  @Bean(name = "customXmlMapper")
  public XmlMapper customXmlMapper() {
    XmlMapper xmlMapper = new XmlMapper();
    xmlMapper.enable(SerializationFeature.INDENT_OUTPUT);
    return xmlMapper;
    // return new Jackson2ObjectMapperBuilder()
    //     .indentOutput(true)
    //     .createXmlMapper(true)
    //     // .propertyNamingStrategy(PropertyNamingStrategy.UPPER_CAMEL_CASE)
    //     .build();
  }

}
