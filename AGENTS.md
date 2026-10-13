
# NIEM API Project Instructions

## Session Bootstrap

- Read `context/README.md` for the architecture and source-of-truth map.
- Read `context/PLANNING.md` for the current one-year priorities and estimates.
- Read the root `README.md` for setup, supported functionality, and documented limitations.
- Inspect `git status --short --branch` before editing and preserve unrelated worktree changes.

## Project Stack

- Java 25, Gradle 9, and Spring Boot 4 are required.
- The application uses Spring MVC, Spring Data JPA, Hibernate Envers, Hibernate Search/Lucene, PostgreSQL, Jackson, Saxon, and CMFTool.
- The `libs/cmftool` Git submodule supplies the `app-cmftool`, `app-scheval`, `lib-cmf`, and `lib-util` Gradle projects.
- The application context path is `/v2`; the default profile is `dev`.
- The database is PostgreSQL. Tests use the separate `test` schema.

## Commands

Run from the repository root. Use `gradlew.bat` on Windows.

- `./gradlew test` runs tests.
- `./gradlew checkstyleMain checkstyleTest` runs Checkstyle.
- `./gradlew build` runs the normal build and verification lifecycle.
- `./gradlew bootRun` starts the application.
- `./gradlew javadoc` generates Javadocs.
- `./gradlew generateOpenApiDocs` regenerates the checked-in OpenAPI artifact.
- `./gradlew submodules` updates the CMFTool submodule recursively; run only when explicitly required.

Database-backed tests require the local PostgreSQL environment variables documented in the root README. Never read or expose values from `.env`.

## Safety Rules

- Do not reset, clean, or overwrite existing user or submodule changes.
- Do not update `libs/cmftool` or replace its local files unless the task explicitly requires a dependency update.
- Do not run destructive database operations against a shared or production database. Use the `test` schema for tests and confirm the target before schema/data changes.
- Treat uploaded filenames, ZIP archives, XML, XSLT, CMF, and spreadsheets as untrusted input. Preserve the planned limits, cleanup, path-safety, and external-resource restrictions when changing those flows.
- Do not add credentials, generated secrets, local database paths, or environment-specific passwords to source control.
- Model writes must remain behind authentication, authorization, audit, validation, lifecycle, and conflict-handling decisions. Do not expose commented CRUD routes casually.
- Do not commit changes unless the user explicitly requests a commit.

## Implementation Guidance

- Follow the existing package boundaries: `db` for persistence, `search` for Lucene search, `transform` for format conversion, `migrate` for version migration, `validation` for artifact checks, and `core` for shared infrastructure.
- Read the relevant controller, service, entity, repository, and tests together before changing behavior.
- Preserve the entity hierarchy and `prev`/`next` migration links.
- Reuse one dependency-closure implementation for subset generation, CMF output, migration, and future model export rather than adding separate recursive traversals.
- Keep CMF version checks aligned with `Config.cmfVersion` and `Config.cmfUri`.
- Prefer DTOs and explicit validation for future write endpoints; do not bind client input directly to audited JPA entities.
- Follow the repository's existing Java formatting, semicolon, Javadoc, and Checkstyle conventions. Global OpenCode instructions provide the default style rules.
- Use Nuxt alias guidance only when working in a Nuxt project; it does not apply to this Java repository.

## Documentation And Validation

- Update `README.md` for developer setup or stable user-visible behavior.
- Update `context/PLANNING.md` when priorities, estimates, or durable work breakdown changes.
- Regenerate `docs/openapi.json` when public API contracts change and review the generated diff.
- Add or update fixtures under `src/test/resources/` for model, CMF, XSD, wantlist, validation, and archive behavior.
- Run the narrowest relevant tests first, then `./gradlew test`, Checkstyle, and `./gradlew build` when practical.
- Test packaged Docker behavior for CMFTool, transformation, validation, and resource-loading changes.
