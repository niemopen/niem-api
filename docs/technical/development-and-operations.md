
# Development And Operations

## Profiles And Configuration

The default profile is `dev`. Other profiles include `staging`, `prod`, `openapi`, and `mep`.

The normal servlet context path is `/v2`; the MEP profile uses `/mep`. Shared configuration includes the base URL, CMF version and URI, page-size limits, JPA schema validation, Lucene index location, Actuator exposure, request logging, JSON formatting, content negotiation, and CORS.

The application imports an optional root `.env` file. Environment variables may also be supplied through the process environment, container configuration, CI variables, or Spring command-line properties. Credentials remain external to source and generated documentation.

Development and OpenAPI profiles retain verbose logging and request payload diagnostics. Staging, production, and MEP override application and web logging to `INFO` and disable request payload logging. The global exception handler logs the request method, target, client address, exception, and a correlation ID without logging request bodies or authorization headers. The correlation ID is returned as `X-Request-ID` and in the problem response. Error responses continue to include application exception messages while this service remains under active development.

Dependency resolution uses Maven Central and the Red Hat GA repository for Red Hat-supported patched dependencies.

Important configuration names include `POSTGRES_URL`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `APP_BASE_URL`, `APP_CORS_ALLOWED_ORIGINS`, `SPRING_PROFILES_ACTIVE`, `HEALTHCHECK_URL`, and the non-secret HTTP deployment expectation variables listed below.

The test profile uses a separate PostgreSQL `test` schema with `ddl-auto: create`. The test profile loads `schema-test.sql` in addition to the shared database-function initialization. Database-backed tests must never target a shared or production schema.

### Configuration Reference

| Variable | Required | Scope | Description |
| --- | --- | --- | --- |
| `POSTGRES_URL` | Database-backed profiles | Application | PostgreSQL JDBC connection URL. |
| `POSTGRES_USER` | Database-backed profiles | Application | PostgreSQL username. |
| `POSTGRES_PASSWORD` | Database-backed profiles | Application | PostgreSQL password supplied outside source control. |
| `APP_BASE_URL` | Staging, production, and MEP | Application/deployment | Public API base used in absolute links and OpenAPI metadata. Required for deployed profiles. |
| `APP_CORS_ALLOWED_ORIGINS` | Staging, production, and MEP | Application/deployment | Browser origins authorized for CORS. Required for deployed profiles. |
| `SPRING_PROFILES_ACTIVE` | Optional | Application | Selects the active Spring profile. |
| `HEALTHCHECK_URL` | Deployment smoke checks | Container/deployment | Health endpoint used by the container and deployment checks. |
| `POSTGRES_DIAGNOSTIC_HOST` | Manual staging diagnostic | CI administration | PostgreSQL host used only for the network reachability probe. |
| `HTTP_EXPECTED_CMF_VERSION` | Staging HTTP checks | CI | Expected CMF version. |
| `HTTP_EXPECTED_CMFTOOL_VERSION` | Staging HTTP checks | CI | Expected CMFTool version. |
| `HTTP_EXPECTED_CMF_TO_XSD` | Staging HTTP checks | CI | Expected CMF-to-XSD result, either `pass` or `known-failure`. |
| `DAST_TARGET_URL` | Staging DAST | CI security checks | Authorized staging target URL. |

## Build And Verification

Run these commands from the repository root:

```bash
./gradlew test
./gradlew checkstyleMain checkstyleTest
./gradlew build
./gradlew javadoc
./gradlew generateOpenApiDocs
```

Use the focused commands in [Testing](testing.md) for transformation, migration, validation, search, and HTTP request verification.

## Packaging And Deployment

The application produces `build/libs/api-2.0.jar`. The Dockerfile runs the packaged application with Amazon Corretto 25, so packaging changes must be checked against that runtime expectation.

Deployment evidence should cover container health, version and CMF/CMFTool metadata, representative transformation and validation operations, HTTP contracts, database connectivity, and rollback behavior. Local completion does not imply staging or production acceptance.

The OpenAPI generation task starts the configured OpenAPI profile, generates `build/openapi.json`, and copies it to `docs/openapi.json`. Environment and property expansion limitations are documented in the OpenAPI section below.

## OpenAPI Documentation

The running API publishes OpenAPI JSON at `/v2/api-docs` and Swagger UI at `/v2/swagger-ui/index.html`. The checked-in generated document is `docs/openapi.json`.

Generate the checked-in document with:

```bash
./gradlew generateOpenApiDocs
```

Known documentation limitations include incomplete JavaDoc definitions for overridden methods and project-property expansion during generation. Multipart upload metadata is explicitly described through `@RequestPart` annotations, while operation controls remain query parameters.

## Release Verification

Before preparing a new application version:

- Update `project.ext.draft` in `build.gradle`.
- Run the Java tests, Checkstyle, Javadocs, OpenAPI generation, and normal build.
- Verify the packaged JAR and container health behavior.
- Run the appropriate local, staging, and production HTTP checks.
- Confirm deployment, database readiness, rollback behavior, and search-index state.

The full release and HTTP evidence procedures are maintained in [Testing](testing.md).

## Search Operations

Development and test profiles disable automatic Lucene indexing to avoid sharing indexes between application contexts. Staging, production, and MEP enable startup indexing. The hidden search-index route can trigger a rebuild, but deployed indexing should be managed through deployment procedures rather than automatic requests.

## CMFTool Submodule

The pinned CMFTool submodule supplies four Gradle projects. Its parent and nested commits are part of the effective API build and must be reviewed together when the dependency baseline changes.

When changing CMF or CMFTool versions, review the bundled CMF schemas under `src/main/resources/validation/niem/cmf`, the configured `app.cmf` and `app.cmftool` values, CMF fixtures, transformation output, and packaged-resource behavior together.
