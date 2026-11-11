
# API Testing Guide

Last reviewed: 2026-11-10

This guide describes the API project's Java tests, HTTP request checks, smoke checks, reporting behavior, and current technical test limitations. It is intended for developers and operators verifying the API and its packaged deployment.

## Test Layers

- **Plain unit tests** run without Spring or PostgreSQL and cover XML mapping, XML validation utilities, and bundled CMF resources.
- **Spring service tests** load selected application services and fixtures, including transformation and CMF validation behavior.
- **Database integration tests** use the PostgreSQL `test` schema and exercise entity services, migration, and search behavior.
- **HTTP request checks** call a running API through committed `.http` files and support local verification, smoke checks, and deployed-environment checks.
- **Golden-file checks** compare stable generated output with committed expected files.
- **GitLab deployment checks** use container health checks and httpYac jobs for curated staging and production API assertions.

## Prerequisites And Commands

| Command | Scope | Current behavior |
| --- | --- | --- |
| `./gradlew test` | All active Java/JUnit tests | Runs plain, Spring, database, transformation, migration, search, and validation tests. Database-backed tests require PostgreSQL configuration. |
| `./gradlew checkstyleMain checkstyleTest` | Java style checks | Checks main and test Java sources; it does not execute API request files. |
| `./gradlew build` | Normal verification lifecycle | Builds the application and runs the configured Gradle verification tasks. |
| `./gradlew httpTest -PhttpEnv=localhost` | Curated httpYac verification | Runs the assertion-backed request tests through the pinned npm package. Use `-PhttpEnv=prod` for production. |
| `./gradlew httpTestFull -PhttpEnv=localhost` | Full httpYac collection | Runs the non-template HTTP request collection, including exploratory requests. |
| `./gradlew httpTestJunit -PhttpEnv=localhost` | Full httpYac JUnit run | Runs the full collection and writes `build/reports/http/http-tests.xml`. |
| `./gradlew httpJunitHtml` | Local HTML report | Converts existing httpYac XML reports into `build/reports/http/html/junit-noframes.html`. |
| `npm run http:test:smoke -- --env localhost` | Safe local smoke checks | Runs metadata and CMF-to-XSD smoke files with quiet output. |
| `npm run http:test:validation-formats -- --env localhost` | Validation media formats | Checks valid CMF validation output as JSON and CSV. |
| `npm run http:test:validation-formats:junit -- --env localhost` | Validation JUnit report | Includes CSV attachment assertions in `build/reports/http/http-validation-formats.xml`. |
| `npm run http:test:golden -- --env localhost` | Transformation golden checks | Runs XSD-to-XSD and CMF-to-CMF HTTP golden comparisons. |
| `npm run http:test:negative -- --env localhost` | Application-level negative check | Sends an invalid CMF and checks the validation report. |
| `npm run http:test:search:rebuild -- --env localhost` | Search index setup | Rebuilds the local Lucene index through the hidden administrative endpoint. Do not run automatically against production. |
| `npm run http:test:search -- --env localhost` | Search API assertions | Checks property/type token and substring search, prefixes, pagination, CMF output, invalid filters, and no-result behavior. |
| `npm run http:test:search:junit -- --env localhost` | Search JUnit report | Writes `build/reports/http/http-search-tests.xml`. |
| `npm run http:test:assertions -- --env localhost` | Curated assertion checks | Covers stable CMF, XSD, XML, message-catalog, NDR, transformation-error, and unsupported-migration responses. |
| `npm run http:test:full -- --env localhost` | Non-template HTTP collection | Excludes dedicated smoke files and templates but includes exploratory and intentional-failure requests. |
| `npm run http:test:junit -- --env localhost` | Full HTTP JUnit report | Writes `build/reports/http/http-tests.xml`. Requests without assertions may have zero test cases. |

The root `package.json` is the private Node package for httpYac request tests. The pinned dependency, shared non-secret environments, and expected CMF, CMFTool, and CMF-to-XSD deployment behavior are defined at the repository root. Credentials belong in ignored environment files or CI variables.

## HTTP Reports

- `build/reports/http/http-tests.xml` contains the full HTTP collection report.
- `build/reports/http/http-smoke-tests.xml` contains the smoke report.
- `build/reports/http/http-golden-tests.xml` contains golden-file results.
- `build/reports/http/http-negative-tests.xml` contains invalid-CMF results.
- `build/reports/http/http-search-tests.xml` contains search assertion results.
- `build/reports/http/http-assertion-tests.xml` contains curated assertion results.
- `build/reports/http/http-validation-formats.xml` contains JSON/CSV validation-format results.
- `build/reports/http/html/junit-noframes.html` contains the combined local HTML report.

The Ant JUnit reporting dependencies are isolated in the `httpJunitReport` Gradle configuration and are not application runtime dependencies.

## Java Test Coverage

The following are actual JUnit test classes. `EntityTest`, `TestData`, and `TestUtils` are helpers rather than standalone test classes.

| Test class | Scope and current limitation |
| --- | --- |
| `gov.niem.tools.api.ApplicationTest` | Loads the full Spring application context. Database initialization depends on selected configuration because the test does not specify the test profile. |
| `gov.niem.tools.api.app.AppControllerTest` | Tests application version-controller behavior, but the class is disabled because its MockMvc setup is incomplete. |
| `gov.niem.tools.api.data.PropertyTest` | Checks property fields, substitution groups, abstract properties, and attribute behavior. The attribute test does not currently assert `isAttribute()`. |
| `gov.niem.tools.api.data.NamespaceTest` | Checks namespace fields and CMF conversion. CMF output is printed rather than compared with an expected document. |
| `gov.niem.tools.api.search.SearchTest` | Covers property/type token and substring search, filters, pagination, and invalid input at the service level. HTTP response, CMF output, index-update, and production comparison coverage remain open. |
| `gov.niem.tools.api.validation.niem.CmfValidationTest` | Validates the bundled CMF model against the bundled CMF schema. |
| `gov.niem.tools.api.validation.xml.XsdNodeMapTest` | Maps XSD source locations to model components. |
| `gov.niem.tools.api.validation.xml.XmlValidationUtilsTest` | Checks temporary and non-temporary validation path handling. |
| `gov.niem.tools.api.validation.xml.XmlValidationServiceTest` | Validates single XSDs, XSD ZIPs, valid and invalid XML instances, and failure locations. |
| `gov.niem.tools.api.validation.xml.XmlNodeMapTest` | Maps XML source locations to document elements. |
| `gov.niem.tools.api.transform.TransformTest` | Covers CMF-to-CMF, XSD-to-CMF, XSD ZIP-to-CMF, CMF-to-XSD ZIP, XSD-to-XSD, CMF-to-JSON Schema, CMF-to-RDF, invalid CMF, and extension validation. Generated ZIP output is compared after extraction. |
| `gov.niem.tools.api.migration.MigrationTest` | Covers single-step, multi-step, and a reduced transform/migration/validation workflow. Single-step and multi-step tests still need semantic migration-report and output assertions. |
| `gov.niem.tools.api.qa.QaServiceTest` | Runs the initial persisted-model QA rule across database, model, version, namespace, entity, and field scopes. |
| `gov.niem.tools.api.qa.QaControllerTest` | Checks the QA rule catalog and JSON run endpoint. CSV and deployed HTTP checks remain open. |
| `gov.niem.tools.api.core.cache.CacheMetadataTest` | Checks published, draft, mixed, and unknown lifecycle classification and newest audited modification dates. |
| `gov.niem.tools.api.core.cache.CacheMetadataAdviceTest` | Checks optional cache headers without changing response bodies and omits freshness metadata when unavailable. |
| `gov.niem.tools.api.core.cache.ReadOnlyEtagHeaderFilterTest` | Checks ETag generation, conditional GET responses, and exclusion of maintenance and write requests. |
| `gov.niem.tools.api.core.config.ApiRouteTest` | Checks entity and relationship routes use configured local, staging, and production base URLs. |
| `gov.niem.tools.api.core.config.CorsConfigTest` | Checks configured origins and exposure of pagination, download, and cache headers. |
| `gov.niem.tools.api.core.PaginationContractTest` | Checks the stable `PagedModel` JSON envelope, search `rank_qname` defaults, and browse/facet/type-usage default sort annotations. |
| `gov.niem.tools.api.db.steward.StewardTest` | Covers steward service operations, slug generation, short-name lookup, serialization, and controller listing. Cascading-delete coverage remains open. |
| `gov.niem.tools.api.db.model.ModelTest` | Covers model add, duplicate handling, edit, find, short-name lookup, label, and serialization. Delete coverage is disabled. |
| `gov.niem.tools.api.db.version.VersionTest` | Covers version add, duplicate handling, edit, find, list, label, and serialization. Delete coverage is disabled. |
| `gov.niem.tools.api.db.namespace.NamespaceTest` | Covers namespace add, duplicate handling, edit, find, list, label, and serialization. |
| `gov.niem.tools.api.db.property.PropertyTest` | Covers property add, duplicate handling, list, and serialization. Edit, delete, find, and label tests are disabled. |
| `gov.niem.tools.api.db.type.TypeTest` | Covers type add, duplicate handling, list, and serialization. Edit, delete, find, and label tests are disabled. |
| `gov.niem.tools.api.db.subproperty.SubpropertyTest` | Builds subproperty fixtures and tests serialization. Most persistence, find, and label tests are disabled. |
| `gov.niem.tools.api.db.facet.FacetTest` | Covers facet setup, add, duplicate behavior, and serialization. Several CRUD and lookup tests are disabled. |

Entity tests use `@ActiveProfiles("test")`, shared transaction setup, programmatic `TestData`, and the PostgreSQL `test` schema. They require a configured database.

To run one Java test class, use a fully qualified name:

```bash
./gradlew :test --tests "gov.niem.tools.api.transform.TransformTest"
```

Transformation output is preserved under `build/transform-output` for review.

## HTTP Smoke Files

The dedicated smoke files are under `src/test/resources/api_requests/smoke/`.

| Request file | Coverage |
| --- | --- |
| `app.http` | Checks `/version`, `/version/cmftool`, and `/version/cmf` return HTTP 200 and `text/plain`. |
| `transform-cmf-to-xsd.http` | Uploads a CMF fixture and checks the CMF-to-XSD response status, ZIP content type, filename, and signature bytes. It is the deployment regression check for the packaged CMFTool resource failure. |
| `validation-cmf-media-types.http` | Checks valid CMF validation output as JSON and CSV, including media type, filename, and CSV header. |
| `transform-xsd-to-xsd-golden.http` | Checks XSD-to-XSD status, content type, filename, and normalized output against the committed XSD golden file. |
| `transform-cmf-to-cmf-golden.http` | Checks CMF-to-CMF status, content type, filename, and normalized output against the committed CMF fixture. |
| `validation-cmf-negative.http` | Checks invalid CMF validation returns a failed validation report. |

The standard smoke command excludes validation-format and golden checks because their response bodies require `--output response` for assertions. The validation-format JUnit adapter preserves CSV attachment assertions that normal httpYac JUnit output omits.

## Golden Output

- `TransformTest` owns service-level transformation comparisons.
- HTTP XSD golden testing verifies multipart binding, response headers, packaged resources, and deployed serialization in addition to service behavior.
- CMF-to-XSD ZIP checks compare entry names and decompressed contents rather than raw ZIP bytes because archive metadata can vary.
- Golden comparisons should normalize only known non-semantic differences such as line endings. Changed namespaces, components, contractually significant ordering, or generated content should fail and require fixture review.

## Full HTTP Collection

The full collection searches `src/test/resources/api_requests/` while excluding dedicated smoke files, `validation/_template.http`, files under `transform/_template/`, and `migration/template.http`.

The collection includes exploratory requests, intentional failure cases, unsupported migration requests, and data requests for missing entities. Requests without explicit expected-result assertions remain execution checks rather than acceptance tests. Some malformed multipart and unsupported-input cases are excluded from curated assertions because proxy or server behavior is not yet stable.

## GitLab Checks

- `check-app-tests` runs `./gradlew test` and publishes Gradle JUnit XML. It requires PostgreSQL variables and the test schema.
- `check-smoke-test` runs container-local `wget` checks for the configured health endpoint, `/version`, and `/stewards/count`. It does not run httpYac.
- `check-http-api-staging` installs the pinned Node dependency and runs curated smoke, golden, invalid-CMF, JSON/CSV validation, stable assertion-backed, and search checks against staging.
- `check-http-api-production` runs smoke, golden, and read-only search assertions against production.
- Deployment jobs retain JUnit and diagnostic artifacts on failure.

Staging verification requires the hosted database, deployed artifact, staging authorization, and environment-scoped CMF/CMFTool expectations. Production currently sets `expectedCmfToXsd` to `known-failure` because the deployed service returns the known `sdF` resource error. After the deployment is corrected, that expectation must change to `pass`.

## Current Technical Limitations

- Deterministic HTTP golden comparisons are incomplete for CMF, JSON, XML, and CSV outputs where the response contract is not yet stable.
- Migration completion-only assertions do not inspect all migrated CMF content or JSON/CSV reports.
- Search HTTP checks need staging and production execution with the expected index data; the index-rebuild setup must not run against production.
- Packaged-container checks do not yet exercise all transformation, validation, and CMFTool resource-loading paths.
- Temporary upload cleanup has known file-lock limitations, and archive extraction and upload limits require additional regression coverage before broader archive workflows are exposed.
- Several entity edit, delete, find, label, and relationship tests remain disabled because public model writes are not yet supported.
- Model-management, wantlist, and subset endpoint acceptance tests do not exist until those endpoints and contracts are implemented.
