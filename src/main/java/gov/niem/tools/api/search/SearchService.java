package gov.niem.tools.api.search;

import gov.niem.tools.api.core.exceptions.BadRequestException;
import gov.niem.tools.api.core.exceptions.NoContentException;
import gov.niem.tools.api.db.ServiceHub;
import gov.niem.tools.api.db.model.Model;
import gov.niem.tools.api.db.namespace.Namespace;
import gov.niem.tools.api.db.property.Property;
import gov.niem.tools.api.db.steward.Steward;
import gov.niem.tools.api.db.type.Type;

import jakarta.annotation.Nullable;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.transaction.Transactional;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import lombok.SneakyThrows;
import lombok.extern.log4j.Log4j2;
import org.hibernate.search.engine.search.query.SearchResult;
import org.hibernate.search.engine.search.sort.SearchSort;
import org.hibernate.search.mapper.orm.Search;
import org.hibernate.search.mapper.orm.massindexing.MassIndexer;
import org.hibernate.search.mapper.orm.scope.SearchScope;
import org.hibernate.search.mapper.orm.session.SearchSession;
import org.hibernate.search.mapper.pojo.massindexing.MassIndexingMonitor;
import org.hibernate.search.mapper.pojo.massindexing.impl.PojoMassIndexingLoggingMonitor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Operations to support database searches.
 */
@Component
@Log4j2
public class SearchService {

  @Autowired
  EntityManager em;

  @Autowired
  ServiceHub hub;

  @Value("${app.search.index-on-startup:false}")
  private boolean indexOnStartup;

  public static final Integer LIMIT_DEFAULT = 100;

  /**
   * Initialize database indexes.  Must be run after application is restarted or
   * searches will return empty results.
   */
  @Transactional
  @EventListener(ApplicationReadyEvent.class)
  public void indexOnApplicationReady() throws Exception {
    if (!indexOnStartup) {
      log.info("Startup index initialization is disabled");
      return;
    }

    this.runIndexer();
  }

  /**
   * Initialize database indexes immediately.
   */
  @SneakyThrows
  @Transactional
  public void runIndexer() {
    log.info("Initializing indexes...");
    MassIndexingMonitor monitor = new PojoMassIndexingLoggingMonitor(10000);
    SearchSession searchSession = Search.session(em);
    MassIndexer indexer = searchSession.massIndexer(
        Steward.class,
        Model.class,
        Property.class,
        Type.class
    )
        .idFetchSize(150)
        .batchSizeToLoadObjects(25)
        .threadsToLoadObjects(6)
        .monitor(monitor);

    indexer.purgeAllOnStart(true);

    try {
      indexer.startAndWait();
    }
    catch (InterruptedException exception) {
      log.warn("Failed to create indexes to support search operations");
      Thread.currentThread().interrupt();
    }
    log.info("Indexer completed");
  }

  /**
   * Defines options for sorting search results.
   */
  public enum SortOrder {

    /**
     * Sort by weighted score, then name, then prefix.
     */
    score_name,

    /**
     * Sort by weighted score, then qname.
     */
    score_qname,

    /**
     * Sort by namespace rank (Core first, then domains, etc.), then qname.
     */
    rank_qname,

    /**
     * Sort by namespace rank (Core first, then domains, etc.), then name, then prefix.
     */
    rank_name,

    /**
     * Sort by name, then prefix.
     */
    name,

    /**
     * Sort by qname.
     */
    qname
  }

  /**
   * Search properties in the database.
   */
  public SearchResult<Property> searchProperty(
      @Nullable String niemVersionNumber,
      @Nullable String[] tokens,
      @Nullable String[] substrings,
      @Nullable String[] prefixes,
      @Nullable String[] types,
      @Nullable String[] stewards,
      @Nullable String[] models,
      @Nullable Boolean isAbstract,
      @Nullable Boolean isElement,
      @Nullable Namespace.Category[] namespaceCategories,
      @Nullable SortOrder sortOrder,
      @Nullable Integer page,
      @Nullable Integer limit
  ) {

    String baseNiem = niemVersionNumber == null
        ? hub.models.currentNiemVersion().getVersionNumber()
        : niemVersionNumber;

    page = adjustPage(page);

    // Make sure limit is within valid range
    limit = adjustLimit(limit);

    // Log parameters
    log.info(String.format("SEARCH properties based on NIEM %s", baseNiem));
    printParameter("token", tokens);
    printParameter("term", substrings);
    printParameter("prefix", prefixes);
    printParameter("type", types);
    printParameter("steward", stewards);
    printParameter("model", models);
    printParameter("namespaceCategory", namespaceCategories);
    printParameter("isAbstract", isAbstract);
    printParameter("isElement", isElement);

    // Set up prefix list
    List<String> prefixList = new ArrayList<>();

    if (prefixes != null) {
      Collections.addAll(prefixList, prefixes);
    }

    String[] searchTokens = copyTerms(tokens);
    String[] searchSubstrings = copyTerms(substrings);
    String[] searchTypes = copyTerms(types);

    // Process namespace prefixes in term arrays
    processQnames(searchTokens, prefixList);
    processQnames(searchSubstrings, prefixList);

    // Process namespace prefixes in type term array
    List<String> typePrefixList = new ArrayList<>();
    processQnames(searchTypes, typePrefixList);

    SearchSession searchSession = Search.session(em);

    SearchResult<Property> result = searchSession
        .search(Property.class)
        // .select(f -> f.field("name_string", String.class))
        .where(f -> f.and().with(and -> {

          // Base NIEM version number
          and.add(f.match().fields("namespace.version.niemVersion.versionNumber")
              .matching(baseNiem));

          if (searchTokens != null && searchTokens.length > 0) {
            // Require every token while allowing each token in any text field.
            List<String> criteria = processTokens(searchTokens);
            for (String criterion : criteria) {
              and.add(f.match().fields("name_tokens", "keywords", "definition")
                  .boost(3f).matching(criterion));
            }
          }

          if (searchSubstrings != null && searchSubstrings.length > 0) {
            // Require every substring across fields using the same n-gram analyzer.
            for (String substring : searchSubstrings) {
              and.add(f.match().fields("name_substring", "keywords_substring",
                  "definition_substring").boost(3f).matching(substring));
            }
          }

          if (!prefixList.isEmpty()) {
            // Search prefixes
            and.add(f.terms().field("namespace.prefix")
                .matchingAny(prefixList));
          }

          if (searchTypes != null && searchTypes.length > 0) {
            // Search property type names
            List<String> criteria = processTokens(searchTypes);
            for (String criterion : criteria) {
              and.add(f.match().field("type.name_substring").matching(criterion));
            }
          }

          if (!typePrefixList.isEmpty()) {
            // Search property type prefixes
            and.add(f.terms().field("type.prefix")
                .matchingAny(typePrefixList));
          }

          if (namespaceCategories != null && namespaceCategories.length > 0) {
            // Search property namespace categories
            and.add(f.terms().field("namespace.category").matchingAny(
                Arrays.stream(namespaceCategories).map(Enum::name).collect(Collectors.toList())));
          }

          // TODO: models
          // if (models != null) {
          //   and.add(f.simpleQueryString().field("namespace.version.model.shortName")
          //       .matching(String.join("|", models)));
          //   and.add(f.match().field("namespace.version.model.shortName").matching(models[0]));
          // }

          // TODO: stewards

          // Search on value of category field if isAbstract or isElement not null
          if (isAbstract == null && isElement == null) {
            // Do nothing
          }
          else if (isAbstract != null && isAbstract
              && isElement != null && !isElement) {
            // Invalid combination: a property cannot be an abstract attribute
            throw new BadRequestException(
                "isAbstract=true and isElement=false is not a valid property filter");
          }
          else if (isAbstract != null && isAbstract) {
            // Abstract element
            and.add(f.match().field("category").matching(Property.Category.abstract_element));
          }
          else if (isAbstract != null && !isAbstract && isElement == null) {
            // Concrete element or attribute
            and.add(f.terms().field("category").matchingAny(
                List.of(Property.Category.attribute, Property.Category.element)));
          }
          else if (isElement != null && isElement) {
            // Element, optionally excluding abstract elements
            and.add(f.match().field("category").matching(
                isAbstract != null && isAbstract
                    ? Property.Category.abstract_element : Property.Category.element));
          }
          else if (isElement != null && !isElement) {
            // Attribute
            and.add(f.match().field("category").matching(Property.Category.attribute));
          }

        }))
        .sort(this.getPropertySort(searchSession.scope(Property.class), sortOrder))
        .fetch(page * limit, limit);

    log.info(String.format("Search runtime: [%s]", result.took()));

    return result;
  }

  /**
   * Search types in the database.
   */
  public SearchResult<Type> searchType(
      @Nullable String niemVersionNumber,
      @Nullable String[] tokens,
      @Nullable String[] substrings,
      @Nullable String[] prefixes,
      @Nullable Type.Category category,
      @Nullable Namespace.Category[] namespaceCategories,
      @Nullable SortOrder sortOrder,
      @Nullable Integer page,
      @Nullable Integer limit) {

    String baseNiem = niemVersionNumber == null
        ? hub.models.currentNiemVersion().getVersionNumber()
        : niemVersionNumber;

    page = adjustPage(page);

    // Make sure limit is within valid range
    limit = adjustLimit(limit);

    // Log parameters
    log.info(String.format("SEARCH types based on NIEM %s", baseNiem));
    printParameter("token", tokens);
    printParameter("term", substrings);
    printParameter("prefix", prefixes);
    printParameter("namespaceCategory", namespaceCategories);

    if (category != null) {
      printParameter("category", category.name());
    }

    // Set up prefix list
    List<String> prefixList = new ArrayList<>();

    if (prefixes != null) {
      Collections.addAll(prefixList, prefixes);
    }

    String[] searchTokens = copyTerms(tokens);
    String[] searchSubstrings = copyTerms(substrings);

    // Process namespace prefixes in term arrays
    processQnames(searchTokens, prefixList);
    processQnames(searchSubstrings, prefixList);

    SearchSession searchSession = Search.session(em);

    SearchResult<Type> result = searchSession
        .search(Type.class)
        .where(f -> f.and().with(and -> {

          // Base NIEM version number
          and.add(f.match().fields("namespace.version.niemVersion.versionNumber")
              .matching(baseNiem));

          if (searchTokens != null && searchTokens.length > 0) {
            // Require every token while allowing each token in either text field.
            List<String> criteria = processTokens(searchTokens);
            for (String criterion : criteria) {
              and.add(f.match().fields("name_tokens", "definition")
                  .boost(3f).matching(criterion));
            }
          }

          if (searchSubstrings != null && searchSubstrings.length > 0) {
            // Require every substring across fields using the same n-gram analyzer.
            for (String substring : searchSubstrings) {
              and.add(f.match().fields("name_substring", "definition_substring")
                  .boost(3f).matching(substring));
            }
          }

          if (!prefixList.isEmpty()) {
            // Search prefixes
            and.add(f.terms().field("namespace.prefix")
                .matchingAny(prefixList));
          }

          if (category != null) {
            and.add(f.match().field("category").matching(category));
          }

          if (namespaceCategories != null && namespaceCategories.length > 0) {
            // Search property namespace categories
            and.add(f.terms().field("namespace.category").matchingAny(
                Arrays.stream(namespaceCategories).map(Enum::name)
                    .collect(Collectors.toList())));
          }

        }))
        .sort(this.getTypeSort(searchSession.scope(Type.class), sortOrder))
        .fetch(page * limit, limit);

    log.info(String.format("Search runtime: [%s]", result.took()));

    return result;
  }

  /**
   * Set the sort order based on the given criteria.
   */
  private SearchSort getPropertySort(SearchScope<Property> scope, SortOrder order) {

    if (order == null) {
      // Default sort
      return scope.sort()
          .field("namespace.rank").then()
          .field("namespace.prefix").then()
          .field("name_sort").toSort();
    }

    switch (order) {
      case name:
        return scope.sort()
            .field("name_sort").then()
            .field("namespace.prefix").toSort();
      case qname:
        return scope.sort()
            .field("namespace.prefix").then()
            .field("name_sort").toSort();
      case rank_name:
        return scope.sort()
            .field("namespace.rank").then()
            .field("name_sort").then()
            .field("namespace.prefix").toSort();
      case rank_qname:
        return scope.sort()
            .field("namespace.rank").then()
            .field("namespace.prefix").then()
            .field("name_sort").toSort();
      case score_name:
        return scope.sort()
            .score().then()
            .field("name_sort").then()
            .field("namespace.prefix").toSort();
      case score_qname:
        return scope.sort()
            .score().then()
            .field("namespace.prefix").then()
            .field("name_sort").toSort();
      default:
        return scope.sort()
            .field("namespace.prefix").then()
            .field("name_sort").toSort();
    }
  }

  /**
   * Set the sort order based on the given criteria.
   *
   * @todo Refactor property and type sort methods into a single method. Was throwing
   *      an error using SearchScope for a Component so temporarily created custom methods
   *      for each.
   */
  private SearchSort getTypeSort(SearchScope<Type> scope, SortOrder order) {

    if (order == null) {
      // Default sort
      return scope.sort()
          .field("namespace.rank").then()
          .field("namespace.prefix").then()
          .field("name_sort").toSort();
    }

    switch (order) {
      case name:
        return scope.sort()
            .field("name_sort").then()
            .field("namespace.prefix").toSort();
      case qname:
        return scope.sort()
            .field("namespace.prefix").then()
            .field("name_sort").toSort();
      case rank_name:
        return scope.sort()
            .field("namespace.rank").then()
            .field("name_sort").then()
            .field("namespace.prefix").toSort();
      case rank_qname:
        return scope.sort()
            .field("namespace.rank").then()
            .field("namespace.prefix").then()
            .field("name_sort").toSort();
      case score_name:
        return scope.sort()
            .score().then()
            .field("name_sort").then()
            .field("namespace.prefix").toSort();
      case score_qname:
        return scope.sort()
            .score().then()
            .field("namespace.prefix").then()
            .field("name_sort").toSort();
      default:
        return scope.sort()
            .field("namespace.prefix").then()
            .field("name_sort").toSort();
    }

  }

  /**
   * Set search response headers to include the total number of hits, the
   * current number of results, and pagination information.
   */
  public void setResponseHeaders(HttpServletResponse response,
      SearchResult<? extends Object> searchResult, Integer page, Integer limit,
      String requestUrl) {

    long total = searchResult.total().hitCount();
    response.setHeader("X-Total-Count", Long.toString(total));

    if (total == 0) {
      throw new NoContentException();
    }

    // Ensure limit is within valid range
    limit = adjustLimit(limit);

    String url = removePageParameter(requestUrl);

    if (page == null) {
      page = 0;
    }

    if (page > 0) {
      // Return link to previous page and first page of search results
      response.setHeader("X-Page-Prev", addPageParameter(url, page - 1));
      response.setHeader("X-Page-First", url);
    }

    long lastPage = (total - 1) / limit;
    if (page < lastPage) {
      response.setHeader("X-Page-Next", addPageParameter(url, page + 1));
      response.setHeader("X-Page-Last", addPageParameter(url, lastPage));
    }

  }

  private Integer adjustPage(Integer page) {
    if (page == null) {
      return 0;
    }
    if (page < 0) {
      throw new BadRequestException("page must be zero or greater");
    }
    return page;
  }

  private Integer adjustLimit(Integer limit) {
    if (limit == null || limit < 1 || limit > LIMIT_DEFAULT) {
      return LIMIT_DEFAULT;
    }
    return limit;
  }

  private String[] copyTerms(String[] terms) {
    return terms == null ? null : terms.clone();
  }

  private String removePageParameter(String requestUrl) {
    if (requestUrl == null || requestUrl.isBlank()) {
      return requestUrl;
    }

    int queryStart = requestUrl.indexOf('?');
    if (queryStart < 0) {
      return requestUrl;
    }

    String baseUrl = requestUrl.substring(0, queryStart);
    String query = requestUrl.substring(queryStart + 1);
    String remaining = Arrays.stream(query.split("&"))
        .filter(parameter -> !parameter.matches("page=-?\\d+"))
        .collect(Collectors.joining("&"));
    return remaining.isEmpty() ? baseUrl : baseUrl + "?" + remaining;
  }

  private String addPageParameter(String requestUrl, long page) {
    String separator = requestUrl.contains("?") ? "&" : "?";
    return requestUrl + separator + "page=" + page;
  }

  private void printParameter(String name, String value) {
    if (value != null) {
      log.info(String.format("--%s: [%s]", name, value));
    }
  }

  private void printParameter(String name, String[] values) {
    if (values != null) {
      printParameter(name, String.join(", ", values));
    }
  }

  private void printParameter(String name, Boolean value) {
    if (value != null) {
      printParameter(name, value.toString());
    }
  }

  private void printParameter(String name, Namespace.Category[] values) {
    if (values != null) {
      printParameter(name, enumsAsStrings(values, ", "));
    }
  }

  /**
   * Converts the given enum array to a string separated by the given delimiter.
   */
  private String enumsAsStrings(Namespace.Category[] enums, String delimiter) {
    return Arrays.stream(enums).map(Enum::name).collect(Collectors.joining(delimiter));
  }

  /**
   * Updates the given arrays. For each term in the terms array, checks to see
   * if it is a qualified name.  If so, removes the prefix and adds it to the
   * prefixes array if not already present.
   */
  private void processQnames(String[] terms, List<String> prefixes) {
    if (terms == null) {
      return;
    }

    for (int i = 0; i < terms.length; i++) {
      String term = terms[i];
      if (term.contains(":")) {
        // Add prefix if unique
        int separator = term.indexOf(':');
        String prefix = term.substring(0, separator);
        if (!prefixes.contains(prefix)) {
          prefixes.add(prefix);
        }

        // Remove the prefix from the term entry
        terms[i] = term.substring(separator + 1);
      }
    }
  }

  /**
   * Splits a token array on camel casing.
   */
  private List<String> processTokens(String[] tokens) {
    String text = String.join(" ", tokens);
    text = text.replaceAll("(?<=[a-z])(?=[A-Z])", " ");
    return Arrays.stream(text.toLowerCase(Locale.ROOT).split("\\s+"))
        .filter(term -> !term.isBlank())
        .collect(Collectors.toList());
  }

}
