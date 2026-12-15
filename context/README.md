
# NIEM API Project Context

Status: Maintained internal source map

This document is the internal orientation index for understanding and changing the NIEM API repository. It identifies the sources of truth and points to durable technical documentation. It is not a replacement for the root README, technical documentation, application source, tests, or generated API artifacts.

## Project Purpose

NIEM API 2.0 is a Java Spring Boot REST API and backend for NIEM tooling. It provides read-oriented access to NIEM and community data models, model search, format transformation, subset migration, validation, and scoped model QA.

The main interchange representation is the NIEM Common Model Format (CMF). The configured CMF version is `1.0.0`.

## Source Authority

Use these sources in this order when they disagree:

- `AGENTS.md` for repository-specific engineering, safety, and validation rules.
- `src/main/java/` for current runtime behavior.
- `src/test/java/` and `src/test/resources/` for supported examples and expected behavior.
- `src/main/resources/` for runtime profiles, schemas, validation rules, and bundled CMF resources.
- `build.gradle`, `settings.gradle`, and `gradle/wrapper/gradle-wrapper.properties` for build and dependency behavior.
- `README.md` for onboarding, supported capabilities, setup, and user-facing limitations.
- `docs/technical/` for maintained developer and operator documentation.
- `docs/openapi.json` for the checked-in generated API description.

Source code, tests, fixtures, configuration, and generated artifacts remain authoritative for actual behavior. Technical documentation explains current behavior but must not become a competing implementation source.

## Technical Documentation

The technical documentation index is [`docs/technical/README.md`](../docs/technical/README.md). It links to the maintained documents for:

- Architecture and package boundaries.
- Persistence and the NIEM data model.
- REST API surface and response behavior.
- Transformation and CMFTool integration.
- Subset migration.
- XML, XSD, CMF, catalog, and NDR validation.
- Lucene search and indexing.
- Resource and upload safety.
- Development, configuration, packaging, and operations.
- Testing and model QA.

## Repository Orientation

- `src/main/java/gov/niem/tools/api/core/` contains shared configuration, exception handling, auditing, file, ZIP, CMF, JSON, CSV, and response helpers.
- `src/main/java/gov/niem/tools/api/db/` contains JPA entities, repositories, services, controllers, and database exceptions.
- `src/main/java/gov/niem/tools/api/search/` contains Lucene indexing and property/type search.
- `src/main/java/gov/niem/tools/api/transform/` contains model format transformation.
- `src/main/java/gov/niem/tools/api/migrate/` contains CMF subset migration between stored model versions.
- `src/main/java/gov/niem/tools/api/qa/` contains scoped, read-only persisted-model QA.
- `src/main/java/gov/niem/tools/api/validation/` contains validation reports, base utilities, web adapters, generic XML and XML Catalog validation, and NIEM CMF, message-catalog, and NDR validation.
- `src/test/resources/api_requests/` contains committed HTTP request examples grouped by endpoint family.
- `libs/cmftool/` is a Git submodule mapped into four Gradle subprojects.
- `db/`, `logs/`, `build/`, and `bin/` are local or generated artifacts and are ignored where applicable.

## Internal Context

- `context/LOCAL.md` is ignored machine-specific collaboration context. Local paths, ports, environment-specific commands, and other machine notes belong there and must not be copied into tracked documentation.

Agent workflow, safety rules, formatting rules, and validation commands belong in `AGENTS.md` and the applicable global workflow instructions. They are intentionally not duplicated here.

## Documentation Boundaries

- `README.md` covers onboarding, stable capabilities, setup, and user-facing limitations.
- `docs/technical/` covers maintained technical behavior for developers and operators.
- `context/` covers internal orientation, decisions, implementation history, and task handoffs.
- The shared planning workspace owns feature scope, estimates, priorities, dependencies, and monthly reporting inputs. Those records are not duplicated in this repository.

Technical documentation and repository context must remain usable from this repository alone. Do not add credentials, secrets, absolute machine paths, external planning paths, or private coordination notes.
