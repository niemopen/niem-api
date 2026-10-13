
# NIEM API Project Context

This document is an internal orientation guide for understanding and changing this repository. It is based on the source, configuration, tests, and documentation present on 2026-10-07. Application source, tests, and current configuration take precedence over this summary when they disagree.

## Project Purpose

NIEM API 2.0 is a Java Spring Boot REST API and backend for NIEM tooling. It exposes read-oriented access to NIEM and community data models and provides model search, format transformation, subset migration, and artifact validation.

The project is intended to:

- Make NIEM tool functionality available as open source through an API.
- Support NIEM reference models, community models, and user data models.
- Avoid requiring users to install the tooling locally.
- Support future model management, model package generation, harmonization, and NDR experimentation.
- Preserve support for older NIEM versions and multiple model serializations.

The main interchange representation is the NIEM Common Model Format (CMF). The currently configured CMF version is `1.0`.

## Documentation And Authority

There was no repository `AGENTS.md` or existing `context/` directory when this file was created. The global workflow at `C:\Users\cm263\.config\opencode\WORKFLOW.md` applies until project-specific instructions are added.

Use these sources in roughly this order:

- `AGENTS.md` for project-specific instructions, safety rules, commands, and validation requirements.
- `src/main/java/` for current runtime behavior.
- `src/test/java/` and `src/test/resources/` for supported examples and expected behavior.
- `src/main/resources/` for runtime profiles, schemas, NDR rules, and CMF resources.
- `build.gradle`, `settings.gradle`, and `gradle/wrapper/gradle-wrapper.properties` for build and dependency behavior.
- `README.md` for product intent, documented capabilities, setup, and known issues.
- `context/PLANNING.md` for the proposed one-year implementation plan, estimates, milestones, and follow-up work.
- `docs/openapi.json` for the checked-in generated API description.
- `status-2026-07-23.md` and `wantlist-outline.md` for recent, unstructured development notes. They were already untracked when this context was created.

This file is internal developer context, not a replacement for user-facing API documentation or the root README.

## Commit Message Guidance

Commit messages should focus on what changed and why it changed for users, maintainers, or the system. Use a concise subject followed by a flat list of details rather than a prose paragraph. Do not repeat standard process information such as regenerated documentation, successful tests, Checkstyle results, or normal build verification in every commit message. Record routine verification in task notes, pull request descriptions, or review conversations instead. Mention verification in a commit message only when it explains an unusual compatibility decision or an important operational constraint.

## Task Records

Use dated task records under `context/tasks/` for implementation work that needs a durable history, review checklist, follow-up list, or handoff record. Use the filename pattern `YYYY-MM-DD-short-name.md`.

- Start each task record with a title, `Status`, and `Date`.
- Use `Active` while work is in progress and `Ready for review` when implementation is complete but user review is pending.
- Use `- [x]` for completed work and `- [ ]` for unresolved validation, follow-up, or next-step items.
- Record completed implementation and validation separately from recommended future work.
- Include known test failures, unavailable tools, environment assumptions, and other limits rather than marking them complete.
- Keep durable roadmap items in `context/PLANNING.md`; use task records for task-specific history and follow-up decisions.
- Do not mark a task `Confirmed` or archive it until the user has reviewed the result.

Recommended sections are `Completed Work`, `Current Behavior`, `Validation And Known Limits`, `Recommended Follow-Up Work`, and `Recommended Next Steps`.

## Repository Map

- `src/main/java/gov/niem/tools/api/Application.java` starts Spring Boot, enables JPA repositories, and defines OpenAPI metadata.
- `src/main/java/gov/niem/tools/api/core/` contains shared configuration, exception handling, auditing, file/ZIP/CMF/JSON/CSV helpers, and response helpers.
- `src/main/java/gov/niem/tools/api/db/` contains JPA entities, repositories, services, controllers, database exceptions, and the `ServiceHub` service aggregator.
- `src/main/java/gov/niem/tools/api/search/` contains Hibernate Search/Lucene indexing and property/type search.
- `src/main/java/gov/niem/tools/api/transform/` contains model format transformation.
- `src/main/java/gov/niem/tools/api/migrate/` contains CMF subset migration between stored model versions.
- `src/main/java/gov/niem/tools/api/validation/` contains validation report types, XML/XSD validation, CMF/message catalog validation, and NDR validation.
- `src/main/resources/application.yaml` contains shared Spring configuration and defaults.
- `src/main/resources/application-*.yaml` contains environment-specific configuration.
- `src/main/resources/schema.sql` enables PostgreSQL support functions and creates the test schema.
- `src/main/resources/validation/` contains bundled CMF, message catalog, XML catalog, NDR XSL, and Schematron support files.
- `src/test/java/` contains unit, Spring context, persistence, search, transformation, migration, and validation tests.
- `src/test/resources/api_requests/` contains HTTP request examples grouped by endpoint family.
- `docs/openapi.json` and `docs/javadoc/` are generated or published documentation artifacts.
- `libs/cmftool/` is a Git submodule mapped into four Gradle subprojects.
- `db/`, `logs/`, `build/`, and `bin/` are local/generated artifacts and are ignored by the root project where applicable.

## Technology And Build

- Java 25 is required by the root application. The current CMFTool source subprojects remain Java 21-compatible until the CMFTool upgrade aligns their build targets.
- Gradle wrapper version is `9.0.0`.
- Spring Boot is configured as `4.1.1`.
- The root Gradle project is named `api` and produces version `2.0`; the draft application version is `2.0-alpha09-SNAPSHOT`.
- The application main class is `gov.niem.tools.api.Application`.
- PostgreSQL is the runtime database.
- Spring Data JPA and Hibernate ORM provide persistence.
- Hibernate Envers provides entity auditing.
- Hibernate Search with Lucene provides property/type indexing and search.
- Jackson handles JSON, XML, CSV, and text-oriented formats.
- Saxon-HE and XML Resolver support XSLT/Schematron validation.
- Zip4j and Commons IO/CSV support uploaded archives and generated reports.
- SpringDoc `3.1.1` generates OpenAPI and serves Swagger UI.
- Lombok reduces Java boilerplate and the Freefair Lombok plugin configures delombok support.

The included submodule is declared in `.gitmodules` as `libs/cmftool`, sourced from `https://github.com/cdmgtri/cmftool.git` on its `main` branch. `settings.gradle` maps its modules as follows:

- `app-cmftool` -> `libs/cmftool/app-cmftool`
- `app-scheval` -> `libs/cmftool/app-scheval`
- `lib-cmf` -> `libs/cmftool/lib-cmf`
- `lib-util` -> `libs/cmftool/lib-util`

The root project depends on all four modules. CMFTool behavior and CMF model classes are therefore part of the effective application behavior even though their source is outside the root project.

## Common Commands

Run these from the repository root. On Windows, use the equivalent `gradlew.bat` command.

- `./gradlew build` builds the application and runs the normal verification lifecycle.
- `./gradlew test` runs the JUnit Platform tests.
- `./gradlew bootRun` starts the API locally.
- `./gradlew checkstyleMain checkstyleTest` runs configured Checkstyle checks.
- `./gradlew javadoc` generates Javadocs under `docs/javadoc/` according to `build.gradle`.
- `./gradlew generateOpenApiDocs` starts the configured OpenAPI profile, generates `build/openapi.json`, and copies it to `docs/`.
- `./gradlew submodules` initializes or updates the CMF submodule recursively from its remote branch.

The Dockerfile expects `build/libs/api-2.0.jar` and runs it with Amazon Corretto 21. Build or deployment changes should be checked against that expected artifact name.

## Runtime Configuration

`src/main/resources/application.yaml` is the shared configuration:

- Default profile is `dev`.
- Servlet context path is `/v2`.
- Local base URL defaults to `http://localhost:8080/v2`.
- CMF version is `1.0` with URI `https://docs.oasis-open.org/niemopen/ns/specification/cmf/1.0/`.
- Page size defaults and maximums are 100.
- JPA schema validation is enabled for normal runtime profiles.
- Hibernate Search uses a local filesystem index under `./db/indexes`.
- Actuator exposes `metrics`, `info`, and `health`.
- Request logging includes query strings and payloads up to 64,000 characters.
- JSON output is indented; content negotiation uses the `mediaType` parameter and defaults to JSON.
- CORS is mapped for all paths.

Profiles currently present are `dev`, `staging`, `prod`, `openapi`, and `mep`. The read configuration files provide database settings through environment variables or the optional root `.env` import. Do not read, copy, or document secret values from `.env`.

The test profile uses a separate PostgreSQL `test` schema and `ddl-auto: create`. `schema.sql` creates the `test` schema and the PostgreSQL `slugify` function, which is used by entity formulas for URL-safe keys.

`Config` also provides:

- Static runtime values for base URL, draft version, CMF version/URI, and CMFTool version.
- Jackson `ObjectMapper` support for Hibernate 7 types.
- An indented custom `XmlMapper`.
- JPA auditing through `SpringSecurityAuditorAware`.
- Content negotiation for JSON, XML, plain text, and CSV.

Security is not enabled in `build.gradle`; the auditing implementation currently supplies a fixed default auditor rather than an authenticated user.

## Domain Model

The persistence graph is hierarchical:

- `Steward` owns ordered `Model` entities.
- `Model` belongs to one `Steward` and owns ordered `Version` entities.
- `Version` belongs to one `Model`, may point to a compatible NIEM reference `Version` through `niemVersion`, and owns `Namespace` entities.
- `Namespace` belongs to one `Version` and owns `Property` and `Type` entities.
- `Property` and `Type` inherit common identity, namespace, version, migration, and search behavior from `Component` and the base entity classes.
- `Property` can reference a `Type`, a substitution-group head `Property`, and contained `Subproperty` associations.
- `Type` can reference a base `Type`, contain data-property usages and `Subproperty` associations, and own `Facet` constraints.
- `Subproperty` joins a containing `Type` to a contained `Property`, with minimum/maximum cardinality, sequence, and definition.
- `Facet` represents a datatype constraint such as enumeration, pattern, length, numeric, or whitespace restriction.

Important base classes are in `db/base/`:

- `BaseEntity` supplies generated IDs, audit fields, JSON/XML identity metadata, route/title contracts, and parent-entity contracts.
- `BaseStewardEntity` and `BaseModelEntity` provide shared steward/model lookup behavior.
- `BaseVersionedEntity` supplies `prev` and `next` links used to map migration histories between releases.
- `BaseVersionEntity` supplies current-version lookup, original-component reuse, deprecation state, version summaries, and NIEM-version lookup.
- `BaseNamespaceEntity` supplies namespace and version summaries for namespace-owned entities.
- `BaseCmfEntity` defines conversion to CMF and adding an entity to a CMF model.

Most database entities are Envers-audited. Database constraints and service-level checks enforce scoped uniqueness, including model within steward, version within model, namespace within version, component within namespace, and subproperty within type/property.

The application uses `Type` broadly for both NDR classes and datatypes. It uses `Subproperty` for what newer NDR terminology calls a child property association.

## REST API Surface

All normal routes are under the `/v2` servlet context. Entity controllers are primarily read-only; create, update, and delete mappings remain commented out in the source.

Application and metadata routes:

- `GET /version` returns API version information.
- `GET /version/cmf` returns configured CMF version information.
- `GET /version/cmftool` returns configured CMFTool version information.

Entity browsing routes:

- `/stewards` lists, retrieves, and counts stewards.
- `/stewards/{stewardKey}/models` lists, retrieves, and counts models. `*` is supported by model lookup as a wildcard for all models.
- `/stewards/{stewardKey}/models/{modelKey}/versions` lists and counts versions, retrieves current/previous/next/history relationships, and exposes version CMF output.
- `/stewards/{stewardKey}/models/{modelKey}/versions/{versionNumber}/namespaces` lists, counts, retrieves, navigates, and formats namespaces.
- The same version scope exposes `/properties`, `/types`, `/subproperties`, and `/facets` list, count, relationship, navigation/history, and selected CMF routes.
- Property routes include keyword search and substitution-group lookups.
- Type routes include base/child relationships, augmentation points, augmentations, augmented types, and usages.
- Subproperty routes identify a type/property association and can return property-association or augmentation CMF representations.

Search routes:

- `GET /search/properties` searches property entities.
- `GET /search/properties/formats/cmf` returns matching properties as CMF JSON or XML.
- `GET /search/types` searches type entities.
- `GET /search/types/formats/cmf` returns matching types as CMF JSON or XML.
- Hidden `GET /search/index` manually triggers a mass index rebuild.

Property search supports NIEM version, token, substring, prefix, type, abstract/element, namespace category, sort order, and page filters. Type search supports NIEM version, token, substring, prefix, category, namespace category, sort order, and page. Search is limited to 100 results, defaults to the current NIEM version, returns `204 No Content` for no hits, and emits `X-Total-Count` plus page navigation headers. Steward and model search filters are accepted in service signatures but are not wired into the controller/service query yet.

Transformation route:

- `POST /transforms/models` consumes multipart form data with `from`, `to`, and `file` fields.
- Supported input kinds are XSD or CMF.
- Supported output kinds are CMF, XSD, RDF/Turtle, and JSON Schema.
- XSD input may be a single `.xsd` or a `.zip` containing schemas and catalogs.
- XSD output is a single file for single-XSD input and a ZIP for ZIP input.

Migration route:

- `POST /migration/cmf` consumes a CMF multipart file plus `from`, `to`, and optional `stewardKey`/`modelKey` fields.
- Defaults are the NIEM steward key `niem` and model key `model`.
- Only stored models with a valid forward `next` migration chain are supported.
- The response is a ZIP containing migrated CMF plus JSON and CSV migration reports.

Validation routes:

- `POST /validation/schemas/xml` validates one XSD or an XSD ZIP.
- `POST /validation/instances/xml` validates XML instances against XSD input.
- `POST /validation/xml-catalog` validates an XML catalog.
- `POST /validation/cmf/xml` validates CMF XML against bundled CMF schemas.
- `POST /validation/message-catalog` validates NIEM 3 MPD or NIEM 5 IEPD catalogs.
- `POST /validation/message-specification` validates a message specification/IEPD ZIP, including catalogs, schemas, XML catalogs, and NDR rules.
- `POST /validation/schemas/ndr` validates XSD input against NDR rules.
- Hidden JSON schema, JSON instance, CMF NDR, CMF QA, schema QA, property QA, and type QA routes are present but currently return `null` or are otherwise unimplemented.

Uploaded files use multipart request-body parts, while transform, migration, and validation operation controls use query parameters. OpenAPI descriptions are regenerated from explicit multipart metadata and method Javadocs.

## Core Workflows

### Persistence And Serialization

Repositories are Spring Data JPA repositories, with services in each entity package and controllers above them. `ServiceHub` injects steward, model, version, namespace, type, property, subproperty, and facet services for cross-entity workflows.

Entities expose JSON/XML-oriented route, identity, title, summary, and type metadata. CMF conversion is implemented on the model content entities but is intentionally incomplete for some higher-level objects. In particular, `Version.toCmf()` currently creates an empty CMF model, while version/namespace CMF controller paths document TODOs for full content assembly.

### Search

`SearchService.runIndexer()` listens for `ApplicationReadyEvent` and mass-indexes `Steward`, `Model`, `Property`, and `Type` into the local Lucene directory. The separate `HibernateSearchIndexBuild` listener is currently disabled because indexing `Version`, `Namespace`, `Subproperty`, and `Facet` has known errors.

The custom Lucene analyzers are defined in `AppLuceneAnalysisConfigurer`:

- `camel` handles tokenized camel-case names, HTML stripping, lowercasing, stemming, and ASCII folding.
- `nGram` handles substring matching with 3-10 character n-grams.
- `case` is a lowercase/ASCII-folding normalizer for sorting.

### Transformation

`TransformService` validates the uploaded file extension, stores input in temporary paths, loads XSD or CMF into a CMF model, then delegates output generation to CMFTool writers. XSD ZIP input is unpacked and all XSD files plus matching XML catalogs are loaded. XSD output is post-processed to repair known CMFTool formatting, import, element-name, namespace-prefix, and conformance-target issues.

`CmfUtils` accepts only the configured CMF URI and `.xml`/`.cmf.xml`-style extensions. It writes CMF XML through CMFTool and derives CMF JSON by moving namespace declarations into an `@context` object.

### Migration

`MigrationService` walks a stored `Version.next` chain one version at a time. Each pass migrates object/data properties, class types, datatypes, facets, subproperties, and augmentation records. Dependencies such as namespaces, property groups, types, and base types are added to the output model as needed. Cardinalities are adjusted when the target model makes the old minimum or maximum invalid. The service records missing components, missing migration links, successful mappings, renamed/moved items, and dependencies in a `TestReport`.

### Validation

`XmlValidationService` performs XML instance, XML Schema, and XML catalog validation using JAXP and custom node/error mapping. `NiemValidationService` selects bundled schemas for CMF and NIEM message catalogs and composes the multi-step message specification validation flow. `NdrValidationService` precompiles bundled Saxon XSL validators for NDR 3.0, 4.0, 5.0, and 6.0 REF/EXT targets plus NDR 6.0 MSG/SUB targets.

NDR results are parsed from SVRL into `Test` and `TestResult` objects, with XPath-derived entity locations where possible. NDR 6 currently uses an older NDR 5-based rule set with a rule-number mapping file, not the latest PSD01 rules. Validation results default to JSON and can be returned as CSV.

## Error And Response Behavior

`GlobalExceptionHandler` returns problem-style JSON and an `X-Error-Message` header. Database-domain exceptions are intended to map to HTTP 422, `BadRequestException` to 400, and `NoContentException` to 204. The generic fallback status construction is fragile and should be treated carefully when changing exception handling.

Content negotiation ignores the normal `Accept` header and uses the `mediaType` parameter. JSON is the default; XML, text, and CSV are explicitly configured. File responses use `ResponseUtils` and preserve generated filenames.

## Testing

The test suite includes:

- `ApplicationTest` for Spring context loading.
- `AppControllerTest` for application metadata endpoints.
- Entity/service tests for stewards, models, versions, namespaces, properties, types, subproperties, and facets.
- CMF conversion/data tests under `src/test/java/gov/niem/tools/api/data/`.
- XML node mapping and XML/XSD validation tests under `validation/xml/`.
- Transformation tests covering CMF, XSD, RDF, JSON Schema, ZIP output, invalid CMF, and extension checking.
- Migration smoke tests for single-step and multi-step migrations.
- Search tests that set up test data and rebuild the index.
- HTTP request examples under `src/test/resources/api_requests/` for manual endpoint testing.

Some tests are disabled or intentionally shallow. Search tests are currently disabled because token/substr search behavior needs repair. Migration tests mainly assert that calls complete successfully rather than inspecting the generated reports in detail. Several database edit/delete/find/label tests are also disabled. A passing build therefore does not prove complete endpoint or output coverage.

## Known Gaps And Risks

The following are current implementation facts to check before making related changes:

- REST write operations for model content are not implemented; the public data API is primarily read-only.
- Type unions, local terminology, legacy NIEM 1.0-2.1 reference properties, NIEM 2.0-2.1 augmentations, special EXT behavior, JSON validation, CMF QA, and component QA remain incomplete.
- Version and namespace CMF assembly is partial; several `toCmf()` implementations are empty, partial, or contain TODOs.
- NDR 6 validation is based on an older mapped rule set and needs a later PSD01 implementation.
- Search filters for steward/model are not active, and some search/index tests are disabled.
- Temporary upload directories can remain because validators or XML tooling retain file locks.
- Uploaded filename/path handling and ZIP extraction should be reviewed carefully before exposing new archive workflows.
- Request payload logging is enabled and can include large or sensitive multipart payloads.
- Authentication/authorization is not enabled; CORS is broadly mapped; audit users are not derived from authenticated security context.
- OpenAPI generation has documented issues with environment/property expansion, overridden Javadocs, and multipart request-body parameter modeling.
- The configured output and application URLs differ between some profiles and the shared `/v2` context path; verify profile-specific URLs before deployment.

## Worktree Snapshot

The worktree was already dirty before this context file was added:

- Branch `dev` was ahead of `gtri/dev` by one commit.
- `libs/cmftool` had submodule modifications.
- `status-2026-07-23.md` was untracked.
- `wantlist-outline.md` was untracked.
- `src/test/resources/validation/xml/wantlist/` was untracked.

Those changes are not part of this context documentation and must not be reverted or folded into unrelated work without explicit direction. The `.env` file exists and is ignored; its values were not inspected or included here.

## Change Guidance

Before changing behavior:

- Read the relevant controller, service, entity, repository, and test together.
- Check whether the behavior crosses the root project and the `libs/cmftool` submodule.
- Preserve the entity hierarchy and `prev`/`next` migration semantics.
- Keep CMF version checks aligned with `Config.cmfVersion` and `Config.cmfUri`.
- Use temporary-file helpers for uploaded artifacts and clean up paths on all applicable paths.
- Update tests and, when behavior is user-visible, the root README and checked-in OpenAPI documentation as appropriate.
- Run the narrowest relevant tests first, then `./gradlew test`, `./gradlew checkstyleMain checkstyleTest`, and `./gradlew build` when practical.
- Do not update the CMF submodule with `./gradlew submodules` unless the task explicitly requires dependency movement.
