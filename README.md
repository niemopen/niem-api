
# NIEM API 2.0

NIEM API 2.0 is a Java Spring Boot REST API and backend for NIEM tooling. It provides read-oriented access to NIEM and community data models, model search, format transformation, subset migration, validation, and scoped model QA.

## Purpose

The API makes NIEM tool capabilities available through an open-source service so clients can use reference models, community models, transformations, searches, and validation without installing the tool suite locally.

The main interchange representation is the NIEM Common Model Format (CMF). The configured CMF version is `1.0.0`.

## Current Capabilities

### Data Models

| Capability | Status |
| --- | --- |
| Stewards, models, versions, and namespaces | Supported |
| Properties, types, subproperties, and facets | Supported |
| Read model content | Supported |
| Create, update, and delete model content through the public API | Not currently supported |
| Type unions and namespace local terminology | Deferred |
| NIEM 1.0-2.1 reference properties and NIEM 2.0-2.1 augmentations | Deferred |
| Special EXT namespace behavior | Deferred |

### Search

The API searches stored property and type content. Search supports NIEM version, token, substring, prefix, type or category, namespace category, sort, and pagination filters where applicable.

Supported search families are properties and types. Code search is not currently supported. See [API Surface](docs/technical/api-surface.md) and [Search](docs/technical/search.md) for route and indexing details.

### Transformation

| Direction | Formats |
| --- | --- |
| Inputs | CMF 1.0.0 and NIEM XML Schemas (XSD) |
| Outputs | CMF, NIEM XML Schemas, NIEM JSON Schema, and RDF/Turtle |

XSD input may be a single schema or a ZIP containing schemas and matching XML catalogs. SSGT Wantlist input and legacy NIEM XML schema output are not currently supported.

See [Transformation](docs/technical/transformation.md) for CMFTool integration, ZIP behavior, and output compatibility details.

### Migration

The API migrates stored CMF subsets through one or more subsequent model versions when a valid forward migration chain exists. It returns migrated CMF plus JSON and CSV migration reports in a ZIP archive.

Migration issues and missing links require manual resolution. Models containing unsupported extensions are not fully supported. See [Migration](docs/technical/migration.md).

### Validation

| Validation | Status |
| --- | --- |
| XML instances against XSD | Supported |
| XML Schemas and XSD ZIPs | Supported |
| CMF XML | Supported |
| XML catalogs | Supported |
| NIEM message catalogs and message specifications | Supported |
| NDR conformance for supported bundled rule sets | Supported with documented limitations |
| JSON instances, JSON Schemas, and additional QA routes | Deferred or incomplete |

See [Validation](docs/technical/validation.md) for supported routes, NDR limitations, and validation resources.

### Model QA

The API exposes scoped, read-only QA checks for persisted model content:

- `GET /v2/qa/rules` lists available rules.
- `POST /v2/qa/runs` runs selected rules and returns JSON or CSV reports.

The initial rule checks complex-object base-type relationships. The current adapter accepts persisted database data only; draft, staged, CMF, XSD, change-request, and broader model-content inputs are not yet supported. See [Model QA](docs/technical/model-qa.md).

## API Documentation

All normal routes are under the `/v2` context path.

- OpenAPI JSON: `docs/openapi.json` or the running API's `/v2/api-docs` endpoint.
- Swagger UI: `/v2/swagger-ui/index.html` on a running API.
- [Technical documentation index](docs/technical/README.md).
- [API testing guide](docs/technical/testing.md).

Read-only `GET` responses may include `X-NIEM-Cache-Context`, `Cache-Control`, `ETag`, and `Last-Modified` headers when lifecycle and audit information are available. Clients must support responses that omit these optional headers.

## Developer Setup

### Requirements

- Java 25.
- Gradle 9 through the included wrapper.
- PostgreSQL for database-backed profiles and tests.
- Node.js and npm for HTTP request checks.

### Build And Run

Build and verify the application:

```bash
./gradlew build
```

Run the application with the default development profile:

```bash
./gradlew bootRun
```

Run the Java style checks:

```bash
./gradlew checkstyleMain checkstyleTest
```

See [Development And Operations](docs/technical/development-and-operations.md) for profiles, packaging, deployment, and configuration details.

### HTTP Request Checks

Install the pinned Node development dependency before running httpYac checks:

```bash
npm install
```

Run the curated local checks:

```bash
npm run http:test:smoke -- --env localhost
npm run http:test:assertions -- --env localhost
```

Use `--env prod` only for the read-only checks intended for production. See the [API testing guide](docs/technical/testing.md) for the full request collection, JUnit reports, golden files, and deployment checks.

## Configuration

Database-backed profiles require these environment variables:

| Variable | Description |
| --- | --- |
| `POSTGRES_URL` | PostgreSQL JDBC connection URL. |
| `POSTGRES_USER` | PostgreSQL username. |
| `POSTGRES_PASSWORD` | PostgreSQL password. Keep it outside source control. |

Deployment and public-link behavior may also use `APP_BASE_URL`, `APP_CORS_ALLOWED_ORIGINS`, `SPRING_PROFILES_ACTIVE`, and `HEALTHCHECK_URL`. See [Development And Operations](docs/technical/development-and-operations.md) for the complete configuration reference.

## Current Limitations

- Public model endpoints are read-only; model-management writes require separate authentication, authorization, audit, validation, lifecycle, and conflict decisions.
- Version and namespace CMF assembly remains partial for some higher-level objects.
- NDR 6 validation uses the official NIEM Open REF, EXT, and SUB rule artifacts with native rule identifiers.
- Some search filters, pagination contracts, generated-output comparisons, migration reports, and deployment checks are not complete.
- Uploaded-file cleanup, archive limits, resource restrictions, and broad security regression coverage are not yet sufficient for larger workflows.

See the technical documentation and source tests for current behavior and evidence.

## CMFTool

The `libs/cmftool` submodule supplies the CMFTool and CMF Gradle projects used by the API. The pinned parent and nested submodule commits are part of the effective build. See [Architecture](docs/technical/architecture.md) and [Development And Operations](docs/technical/development-and-operations.md) before changing the dependency baseline.
