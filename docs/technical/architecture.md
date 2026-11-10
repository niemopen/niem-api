
# Architecture

## Purpose

NIEM API 2.0 is a Java Spring Boot REST API and backend for NIEM tooling. It provides read-oriented access to NIEM and community data models, model search, format transformation, subset migration, validation, and scoped model QA.

The main interchange representation is the NIEM Common Model Format (CMF). The configured CMF version is `1.0.0`.

## Technology Stack

- Java 25 is required by the root application.
- Gradle wrapper version is `9.0.0`.
- Spring Boot is configured as `4.1.1`.
- PostgreSQL is the runtime database.
- Spring Data JPA and Hibernate ORM provide persistence.
- Hibernate Envers provides entity auditing.
- Hibernate Search with Lucene provides property and type indexing and search.
- Jackson handles JSON, XML, CSV, and text-oriented formats.
- Saxon-HE and XML Resolver support XSLT and Schematron validation.
- Zip4j and Commons IO/CSV support uploaded archives and generated reports.
- SpringDoc `3.1.1` generates OpenAPI documentation and serves Swagger UI.
- Lombok reduces Java boilerplate and the Freefair Lombok plugin provides delombok support.

## Package Boundaries

- `gov.niem.tools.api.core` contains shared configuration, exception handling, auditing, file, ZIP, CMF, JSON, CSV, and response helpers.
- `gov.niem.tools.api.db` contains JPA entities, repositories, services, controllers, database exceptions, and the `ServiceHub` aggregator.
- `gov.niem.tools.api.search` contains Hibernate Search/Lucene indexing and property/type search.
- `gov.niem.tools.api.transform` contains model format transformation.
- `gov.niem.tools.api.migrate` contains CMF subset migration between stored model versions.
- `gov.niem.tools.api.qa` contains scoped, read-only persisted-model QA.
- `gov.niem.tools.api.validation` contains validation reports, XML/XSD validation, CMF and message-catalog validation, and NDR validation.

## CMFTool Integration

The `libs/cmftool` submodule supplies the `app-cmftool`, `app-scheval`, `lib-cmf`, and `lib-util` Gradle projects. The root project depends on these projects, so CMFTool behavior and CMF model classes are part of the effective API behavior even though their source is outside the root project.
