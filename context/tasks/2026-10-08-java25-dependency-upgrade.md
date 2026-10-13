
# Java 25 And Dependency Upgrade

Status: Active
Date: 2026-10-08

Upstream CMF/CMFTool updates, the abstract-property regression fixture, upstream Javadoc fixes, and GitHub Packages publication are documented but on hold pending developer guidance and release planning.

## Decision Summary

Moving the project to Java 25 is reasonable as part of the planned dependency refresh. The newer upstream CMFTool release targets Java 25, and the application already needs a coordinated CMFTool and CMF update. This should be treated as a staged upgrade rather than an update of every dependency to its newest available version.

Java 25 is not expected to be the primary source of functional risk. The larger risks are CMFTool API and output changes, Spring Boot compatibility, resource packaging, and incompatible major-version dependency changes.

## Current Baseline

- The root application now requires Java 25 and configures a Java 25 toolchain.
- The Gradle wrapper uses Gradle `9.1.0`.
- The Dockerfile uses `amazoncorretto:25-alpine-jdk`.
- Spring Boot is currently `4.1.1`.
- The CMFTool source is included through four Gradle subprojects under `libs/cmftool`.
- The current CMFTool dependency graph forces Saxon `12.8` and XML Resolver `6.0.14`.
- The current resolved Lombok version is `1.18.40`, which supports Java 25.
- The current SpringDoc version is `3.1.1`.
- Hibernate ORM and Envers are pinned to `7.1.6.Final` for compatibility with Hibernate Search `8.1.2.Final`.
- The Java 25 `compileJava` task now succeeds, with existing deprecation warnings in CMFTool and Gson usage.
- The CMFTool subprojects now emit Java 25-compatible bytecode through the upgraded Kotlin Gradle build.
- The legacy untracked JARs previously present in `libs/cmftool` were removed from the working tree after confirming Gradle does not use them.

## Existing CMFTool Customizations

- The current CMFTool checkout is at `eca2bdd`, tagged `v1.1.0`.
- The previous customized CMFTool checkout was `d15273e`, which changed `OfDefinition.java` so JSON Schema generation did not access a missing first cardinality when an abstract property had no substitutions.
- CMFTool `v1.1.0` removes the old JSON implementation, including `OfDefinition.java`, and replaces it with `ModelToJSONSchema`; the old fix was reviewed and not cherry-picked directly.
- The nested Common Model Format submodule is at `960755b`, whose tree matches CMF `v1.0.0`; this is the gitlink recorded by CMFTool `v1.1.0`.
- The CMF `v1.0.0` update changes schema ordering and documentation, adds `structures:appliesToParent` attributes, updates the CMF version metadata, and removes duplicated dependency schema content from the message schema resources.
- The upstream Common Model Format repository now has a `v1.0.0` tag at commit `d326152`, released on 2026-10-06.
- The untracked JARs in `libs/cmftool` are not referenced by the current Gradle build and should be treated as historical artifacts or workarounds until their purpose is confirmed.

Before changing the CMFTool submodule:

- [x] Review the `d15273e` diff and determine whether the CMFTool 1.1 JSON implementation supersedes it; no direct cherry-pick was made.
- [x] Compare the beta.3 CMF schema changes with CMF `v1.0.0` rather than carrying the old gitlink forward automatically.
- [x] Decide that the beta.3 CMF changes are included by CMF `1.0.0` and the old JSON fix must be covered by the new CMFTool JSON tests and application outputs.
- [ ] Do not delete the untracked JARs until their provenance and purpose are confirmed, but do not add them to the application build.

Migration findings so far:

- [x] Fetched and compared the CMF `v1.0.0` tag with the local beta.3 checkout.
- [x] Switched the nested CMF submodule to the CMFTool-recorded commit `960755b`, whose tree matches CMF `v1.0.0`.
- [x] Compiled the application successfully after the nested CMF switch.
- [x] Ran the `lib-cmf` test suite successfully.
- [x] Reran the root `TransformTest` suite successfully after the PostgreSQL credentials were updated; all 9 tests passed under Java 25.
- [x] Refresh the root CMF validation resources and CMF fixtures for `v1.0.0`.
- [x] Reran application CMF validation using the bundled `v1.0.0` model and schema resources.
- [x] Verified the CMF validation resources are packaged in the executable application JAR and nested `lib-cmf` JAR.
- [x] Added and passed a focused `CmfValidationTest` for the bundled CMF `1.0.0` resources.
- [x] Ran `checkstyleTest` after adding the CMF validation test.
- [x] Switched the parent CMFTool submodule to upstream `v1.1.0` at `eca2bdd` and aligned its nested CMF gitlink to `960755b`.
- [x] Added the root Gradle version catalog, type-safe project accessors, shared repositories, and CMFTool subproject test dependencies required by CMFTool `v1.1.0`.
- [x] Adapted the application to `ModelToJSONSchema`, the CMF model API changes, and set-based substitution groups.
- [x] Regenerated JSON Schema, RDF, and XSD transformation fixtures for the CMFTool `v1.1.0` writers.
- [x] Added a single-XSD golden test and preserved generated ZIP/single-XSD outputs under `build/transform-output` for review.
- [x] Ran `lib-util:test` and `lib-cmf:test` successfully with the upgraded CMFTool.
- [x] Updated application CMFTool metadata to `1.1.0` and documented pinned submodule updates.
- [x] Confirmed a representative database test class passes in isolation; the previous full-suite failures were caused by shared Lucene index lock contention between application contexts.
- [x] Replaced source commenting for search indexing with `app.search.index-on-startup`; development and test disable it, staging and production enable it.
- [x] Ran the full root test suite successfully after the search-index configuration change.
- [x] Ran `checkstyleMain`, `checkstyleTest`, and `bootJar` successfully under Java 25.
- [x] Updated the OpenAPI profile to import the root `.env` without embedding database credentials.
- [x] Generated OpenAPI documentation successfully under Java 25.
- [x] Ran the normal `./gradlew build` lifecycle successfully under Java 25.
- [x] Ran a packaged-JAR smoke test: `/v2/version/cmftool` returned `1.1.0` and CMF-to-XSD returned a valid XSD ZIP.
- [x] Added explicit multipart OpenAPI part metadata, regenerated `docs/openapi.json`, and removed the incorrect repeated XML catalog descriptions.
- [x] Compared multipart request-body and query-parameter modeling; retained scalar operation controls as `@RequestParam` and kept uploaded files as `@RequestPart` with explicit OpenAPI metadata.
- [x] Updated all transform and migration `.http` request fixtures to use query parameters for scalar operation controls.
- [x] Verified Swagger-style multipart binding against the packaged application JAR; CMF-to-XSD returned a valid XSD ZIP.
- [x] Exclude CMFTool subprojects from API Javadocs; API Javadocs now pass. Upstream CMFTool Javadoc errors remain tracked in the integration issue register.
- [x] Upgraded Spring Boot to `4.1.1` and SpringDoc to `3.1.1`.
- [x] Pinned Hibernate ORM and Envers to `7.1.6.Final` because Hibernate Search `8.1.2.Final` is not binary-compatible with Boot-managed ORM `7.4.5.Final`.
- [ ] Decide whether to upgrade Hibernate Search or retain the temporary ORM `7.1.6.Final` compatibility pin.
- [x] Re-ran the full test suite, Checkstyle, OpenAPI generation, and normal build successfully after the Spring upgrade.
- [x] Verified API Javadocs still pass with CMFTool Javadocs excluded after the Spring upgrade.

## Java 25 Requirements

- [x] Upgrade the Gradle wrapper to at least `9.1.0`, which provides official Java 25 support.
- [x] Change the root application Java toolchain to Java 25.
- [x] Align the CMFTool subproject toolchains with the selected CMFTool release and Java 25 target.
- [x] Update the project Docker runtime image to a Java 25 Corretto image.
- [x] Update local developer and project instructions; no CI configuration is currently present in this repository.
- [x] Upgrade Lombok to a Java 25-compatible release, `1.18.40`.
- [x] Verify the existing Freefair Lombok plugin with Java 25 and Lombok `1.18.40`.
- [x] Generate API Javadocs with CMFTool excluded; OpenAPI generation and packaged-JAR transformation smoke tests pass. Upstream CMFTool Javadocs remain a separate project follow-up.

Java 25 can run Java 21 bytecode during a transition, but that will not be sufficient for consuming CMFTool releases that require Java 25 for compilation. The final CMFTool 1.1 integration should use Java 25 consistently for compilation and runtime.

## CMFTool And CMF Upgrade

The current integration is a source-based Gradle submodule, which is preferable while the CMFTool API and resource behavior are being evaluated. The parent CMFTool repository and nested Common Model Format repository must be updated and pinned to reviewed commits together.

Do not rely on the current Gradle `submodules` task's `--remote` behavior for reproducible builds. Update the parent and nested submodules intentionally, then commit the resulting gitlink changes.

The upstream CMFTool `1.1.0` line targets Java 25. Its current bundle metadata reports `cmfVersion=1.1.0`, but that is a CMFTool/library release value and must not be confused with the CMF specification version or namespace URI. The CMFTool release and CMF `1.0.0` tag should be evaluated together. CMFTool also contains a rewritten resource loader and XSD writer that avoid assuming resources are ordinary files on disk. This is relevant to the server-only error:

```text
Cannot invoke "java.io.File.toURI()" because "sdF" is null
```

The current CMFTool resource loader can return `null` when built-in schemas such as `/xsd/niem5/adapters/niem-xs.xsd` are not found in the expected exploded-directory layout. The XSD writer then dereferences that value. The upgrade must verify that the built-in `xsd/niem3` through `xsd/niem6` resources are present in the packaged `lib-cmf` JAR and that CMF-to-XSD works from the executable application JAR.

The CMF `v1.0.0` namespace URI remains `https://docs.oasis-open.org/niemopen/ns/specification/cmf/1.0/`, so the application URI check remains unchanged. The bundled validation files and root README now identify CMF `1.0.0`.

If the Java 25 CMFTool API is not yet compatible with the application, backport the newer classpath-resource handling to a pinned Java 21-compatible CMFTool commit rather than copying static resources into the root application.

## Dependency Scope

The following changes should be considered together with Java 25:

- Gradle `9.1.0` or later.
- A stable Spring Boot 4 release compatible with Java 25.
- A SpringDoc release intended for Spring Boot 4.
- Java 25-compatible Lombok and Freefair plugin versions.
- The reviewed CMFTool and CMF versions.

The following major upgrades should not be bundled automatically:

- Hibernate ORM 8.
- Hibernate Search 9.
- Saxon 13.
- Log4j 3.
- A full Jackson 3 application migration.

Keep these on compatible stable versions initially and upgrade them separately unless the selected Spring Boot or CMFTool version requires otherwise. In particular, CMFTool's Saxon and XML Resolver requirements should remain authoritative for CMFTool-backed transformations and validation.

## Staged Implementation Plan

- [x] Establish a clean baseline with Java 21 and record the current CMFTool and nested CMF commits.
- [x] Upgrade the Gradle wrapper and root Java 25 build/runtime configuration without changing application behavior.
- [x] Align the CMFTool subproject Java target as part of the CMFTool upgrade.
- [x] Upgrade Lombok, Freefair, Spring Boot, and SpringDoc to compatible stable versions.
- [x] Update CMFTool and the nested CMF submodule to reviewed pinned commits.
- [x] Resolve the compile-time CMFTool API changes and verify the required static resources.
- [x] Run focused transformation tests, including CMF-to-XSD and packaged-JAR execution.
- [x] Run the full test suite and Checkstyle under Java 25.
- [x] Generate API Javadocs with CMFTool excluded; OpenAPI generation and the normal build lifecycle pass. Upstream CMFTool Javadocs remain a separate project follow-up.
- [ ] Build and run the Docker image using the same Java 25 runtime planned for staging and production.
- [ ] Upgrade remaining dependencies individually after the Java and CMFTool baseline is stable.

## Acceptance Criteria

- [x] The application builds reproducibly with the pinned parent and nested CMFTool submodules.
- [x] Gradle runs with Java 25 and the selected wrapper version in local development; CI configuration is not present in this repository.
- [ ] Staging and production execute the same Java 25-compatible packaged artifact.
- [x] CMF-to-XSD transformation succeeds from both the development classpath and executable JAR.
- [x] Built-in CMFTool schemas and other static resources are present in the packaged dependency JAR.
- [x] Existing CMF, XSD, RDF, JSON Schema, validation, migration, database, and search tests pass.
- [ ] No dependency upgrade introduces an unreviewed major-version API or output behavior change.
- [x] The root README, project instructions, deployment configuration, and durable context documents describe Java 25 requirements.

## Session Handoff

Current integrated versions:

- Java `25.0.4.1`.
- Gradle `9.1.0`.
- Spring Boot `4.1.1`.
- SpringDoc `3.1.1`.
- Hibernate Search `8.1.2.Final`.
- Hibernate ORM and Envers `7.1.6.Final`, pinned for Hibernate Search compatibility.
- CMFTool `v1.1.0` at `eca2bdd`.
- Nested CMF tree `960755b`, matching CMF `v1.0.0`.

Verified commands:

- `./gradlew test` passes.
- `./gradlew build` passes.
- `./gradlew checkstyleMain checkstyleTest` passes.
- `./gradlew generateOpenApiDocs` passes.
- `./gradlew javadoc` passes with CMFTool subproject Javadocs disabled.
- Packaged-JAR CMF-to-XSD smoke testing passes.

Next recommended work:

- Review the regenerated `docs/openapi.json` before staging; SpringDoc changed unrelated multipart file descriptions to `An XML catalog file.` and changed several schema formats.
- Decide whether to keep the Hibernate ORM `7.1.6.Final` pin or upgrade Hibernate Search and ORM together.
- Keep CMF/CMFTool upstream changes, JSON ordering guidance, Maven publication, and the abstract-property regression fixture on hold.
- Use `context/cmf-cmftool/transform-output-review.md` to review the previous and updated JSON Schema, RDF, ZIP XSD, and single-XSD outputs.

The legacy untracked JARs were moved out of `libs/cmftool`. The root `.gitmodules` now points to `https://github.com/niemopen/cmftool.git`, and the parent CMFTool gitlink is intended to be staged with the dependency upgrade.
