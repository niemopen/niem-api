
# CI Test Database And Context Isolation

Status: Ready for review
Date: 2026-10-13

This task records the GitLab database configuration, Spring profile handling, shared-schema protection, test-report artifacts, and test-context reductions used to stabilize the application test job.

## Completed Work

- [x] Standardized database configuration on `POSTGRES_URL`, `POSTGRES_USER`, and `POSTGRES_PASSWORD` across development, staging, production, MEP, OpenAPI, and test configuration.
- [x] Documented the generic database variable contract for local `.env` files and GitLab environment-scoped variables.
- [x] Added CI preflight validation for the required PostgreSQL variables without printing their values.
- [x] Made the CI test job explicitly export the datasource variables before Gradle runs.
- [x] Removed the global `test` profile override so unannotated tests use the default `dev` profile and loaded `public` model data.
- [x] Preserved explicit `@ActiveProfiles("test")` behavior for database CRUD and search tests that use the isolated `test` schema.
- [x] Added the `shared-database-tests` GitLab resource group to prevent concurrent dev and staging test jobs from modifying the shared test schema simultaneously.
- [x] Limited CI test-job Hikari pools to one connection with zero idle connections to avoid exhausting the shared PostgreSQL connection limit.
- [x] Uploaded Gradle HTML test reports, the Gradle Problems report, and raw JUnit XML as always-retained job artifacts.
- [x] Exposed the Gradle test report through the GitLab job interface.
- [x] Removed `Application.class` and JPA configuration from `TransformTest`, making transformation tests database-free while initializing the CMF constants they require.
- [x] Converted XML node, XML utility, and XML validation-service tests to plain JUnit tests without Spring contexts.
- [x] Confirmed that `ApplicationTest` remains a full application smoke test and `MigrationTest` remains database-backed because it requires JPA and `ServiceHub`.

## Current Behavior

- CI test jobs use environment-scoped generic PostgreSQL variables and a shared database connection.
- Tests annotated with `@ActiveProfiles("test")` use the `test` schema and create their test structures there.
- Unannotated data, migration, and application tests use the default `dev` profile and the preloaded `public` model data.
- Transformation and XML validation tests do not initialize the application JPA context.
- Test jobs sharing the database are serialized by the `shared-database-tests` resource group.
- The GitLab job provides links to Gradle test and Problems reports in addition to the pipeline Tests tab.

## Validation And Known Limits

- [x] Focused transformation tests passed after removing the application and JPA context from `TransformTest`.
- [x] Focused XML validation and node-map tests passed after converting them to plain JUnit tests.
- [x] `checkstyleTest` passed after the test-context changes.
- [x] `git diff --check` passed for the CI and test changes.
- [x] The complete `check-app-tests` job passed in GitLab after the latest test-context and Hikari changes.
- [x] Confirmed that the GitLab job completed without PostgreSQL connection-slot exhaustion and uploaded the Gradle and JUnit reports.
- [ ] The shared staging database remains a concurrency and operational dependency even though CI jobs are serialized.
- [ ] The GitLab `dev`, `staging`, `prod`, and `mep` environment scopes must each provide the generic database variables.
- [ ] A shared database connection limit can still affect application deployments or other external clients outside the CI resource group.
- [ ] Java 25 Lombok, Lucene native-access, and Gradle deprecation warnings remain for separate maintenance review.

## Recommended Next Steps

- [x] Push the latest CI and test-context changes and rerun the `check-app-tests` job on `dev`.
- [x] Confirm the first-run log shows no PostgreSQL connection-slot exhaustion and that the Gradle report is available from the job page.
- [ ] Repeat the test job on `staging` only after confirming that the shared resource-group lock behaves as expected across branches.
- [ ] Review the database connection limit and active sessions with the database administrator if the constrained CI pools still exhaust available slots.
- [ ] Keep the shared schema and serialized resource group documented until a separate CI database or per-pipeline schema becomes available.
