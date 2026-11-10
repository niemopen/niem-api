
# Changelog

## Unreleased

**Added**

- Added the first scoped, read-only model-QA step: one `TYPE.BASE.COMPLEX_OBJECT` rule plus an initial rule registry, scope resolver, controller, and report harness designed to support additional QA rules later. This is not the complete model-QA feature.
- Added quick post-deployment HTTP smoke checks for health, metadata, transformation, and validation behavior.
- Added a fuller post-deployment assertion suite for validation, transformation, search, migration, response formats, and expected error behavior, with JUnit reporting and retained diagnostics.
- Added cache lifecycle metadata, conditional GET support through ETags, and last-modified response headers for eligible read-only responses.

**Changed**

- Updated CMF to `1.0.0` and CMFTool to `1.1.0`, refreshed the bundled CMF validation schemas, and updated CMF transformation and validation test fixtures and cases.
- Updated the Java 25 root dependency baseline, including Spring Boot, Hibernate, SpringDoc, and related build compatibility.
- Updated CMFTool dependency to fork to resolve issues discovered during testing.
- Made entity and OpenAPI links use the configured public API base URL for local, staging, and production deployments.
- Repaired property and type search predicates, prefix behavior, filters, pagination, and deployment verification.
- Fixed OpenAPI parameter documentation so multipart file uploads are represented as request-body parts while operation controls remain query parameters.

**Build and Delivery**

- Updated the build pipeline with database isolation, standardized database variables, retained test reports, and GitLab security scanning.

## `2.0-alpha07`

Model-browsing and API usability milestone: [`2.0-alpha07-browse`](https://github.com/niemopen/niem-api/milestone/7).

**Model Browsing and Relationships**

- Added collection count endpoints and Spring pagination for large model and search requests, including total-count and navigation response headers ([#83](https://github.com/niemopen/niem-api/issues/83), [#88](https://github.com/niemopen/niem-api/issues/88)).
- Added lineage endpoints for previous, next, and historical versions and exposed version descriptions and links ([#91](https://github.com/niemopen/niem-api/issues/91), [#95](https://github.com/niemopen/niem-api/issues/95)).
- Added endpoints for type inheritance chains and immediate children, property substitutions, and the property and augmentation relationships of a type ([#96](https://github.com/niemopen/niem-api/issues/96), [#97](https://github.com/niemopen/niem-api/issues/97), [#116](https://github.com/niemopen/niem-api/issues/116), [#117](https://github.com/niemopen/niem-api/issues/117), [#118](https://github.com/niemopen/niem-api/issues/118), [#119](https://github.com/niemopen/niem-api/issues/119)).
- Added current-version lookup and current-version counterpart fields to entity results ([#120](https://github.com/niemopen/niem-api/issues/120)).
- Added related-entity `@id` labels to summaries, content style information for properties, namespace ranking, and ordering that places NIEM content before other models ([#99](https://github.com/niemopen/niem-api/issues/99), [#113](https://github.com/niemopen/niem-api/issues/113), [#114](https://github.com/niemopen/niem-api/issues/114), [#115](https://github.com/niemopen/niem-api/issues/115)).

**Search and Representation Changes**

- Added group and namespace-category filters to property searches and namespace-category filtering to type searches ([#121](https://github.com/niemopen/niem-api/issues/121), [#122](https://github.com/niemopen/niem-api/issues/122)).
- Changed facet identifiers so the category and value are separated by `/` rather than `=`. Clients constructing facet URLs must use the new form ([#77](https://github.com/niemopen/niem-api/issues/77)).
- Restructured CMF routes to support additional output formats and temporarily removed the `api` namespace prefix from XML results while namespace declarations are corrected.
- Added deterministic sorting for entities, unproxied results, and components.

**Build and Delivery**

- Added the project pipeline and updated file permissions for automated builds and deployment.

## `2.0-alpha06`

General update and cleanup milestone: [`2.0-alpha06-update`](https://github.com/niemopen/niem-api/milestone/6).

**CMF, Migration, and Model Updates**

- Updated the CMFTool dependency and corrected CMF serialization and XSD transformation behavior ([#27](https://github.com/niemopen/niem-api/issues/27)).
- Fixed serialization in version GET endpoints ([#79](https://github.com/niemopen/niem-api/issues/79)).
- Fixed a migration failure that returned HTTP 500 for valid migration requests ([#84](https://github.com/niemopen/niem-api/issues/84)).
- Added child-property sorting by sequence number ([#112](https://github.com/niemopen/niem-api/issues/112)).

**Validation and Error Reporting**

- Added draft NDR 6.0 validation by adapting the NDR 5.0 rule set, updating namespaces, and mapping rule numbers to draft 6.0 identifiers ([#73](https://github.com/niemopen/niem-api/issues/73)).
- Added rule links to validation reports and improved skipped-schema categories and result information ([#87](https://github.com/niemopen/niem-api/issues/87), [#103](https://github.com/niemopen/niem-api/issues/103), [#104](https://github.com/niemopen/niem-api/issues/104)).
- Fixed empty CSV validation responses and missing NDR 3.0 and 6.0 validation results ([#110](https://github.com/niemopen/niem-api/issues/110), [#111](https://github.com/niemopen/niem-api/issues/111)).
- Removed temporary-directory paths from validation error messages and added clearer handling for unsupported CMF versions ([#85](https://github.com/niemopen/niem-api/issues/85), [#86](https://github.com/niemopen/niem-api/issues/86)).

**Project and Developer Workflow**

- Added HTTP request examples and expanded tests for transformations, migration, validation, application endpoints, model data, and search ([#65](https://github.com/niemopen/niem-api/issues/65)).
- Updated the README and Javadocs/OpenAPI documentation ([#62](https://github.com/niemopen/niem-api/issues/62), [#63](https://github.com/niemopen/niem-api/issues/63)).
- Updated Spring Boot, Gradle, CMF/CMFTool, and other dependencies, and established the deployment process ([#100](https://github.com/niemopen/niem-api/issues/100), [#101](https://github.com/niemopen/niem-api/issues/101), [#107](https://github.com/niemopen/niem-api/issues/107)).

**Known Limitations**

- NDR 6.0 validation uses an older NDR 5-derived mapping rather than the approved NDR 6.0 PS01 rules; final SET-rule support remains tracked in [#74](https://github.com/niemopen/niem-api/issues/74).

## `2.0-alpha05`

Validation milestone: [`2.0-alpha05-validate`](https://github.com/niemopen/niem-api/milestone/5).

- Added JSON validation reports ([#48](https://github.com/niemopen/niem-api/issues/48)) and CSV validation report summaries ([#49](https://github.com/niemopen/niem-api/issues/49)).
- Added CMF XML validation ([#50](https://github.com/niemopen/niem-api/issues/50)).
- Added NIEM message-catalog validation ([#53](https://github.com/niemopen/niem-api/issues/53)).
- Added NDR conformance validation for NIEM XML Schemas ([#54](https://github.com/niemopen/niem-api/issues/54)).
- Added XML Schema validation ([#55](https://github.com/niemopen/niem-api/issues/55)) and XML catalog validation ([#56](https://github.com/niemopen/niem-api/issues/56)).

## `2.0-alpha04`

Migration milestone: [`2.0-alpha04-migrate`](https://github.com/niemopen/niem-api/milestone/4).

- Added migration of a supported model version to a more recent version ([#37](https://github.com/niemopen/niem-api/issues/37)).

## `2.0-alpha03`

Search milestone: [`2.0-alpha03-search`](https://github.com/niemopen/niem-api/milestone/3).

- Added property search ([#38](https://github.com/niemopen/niem-api/issues/38)).
- Added type search ([#39](https://github.com/niemopen/niem-api/issues/39)).

## `2.0-alpha02`

Model browsing milestone: [`2.0-alpha02-model`](https://github.com/niemopen/niem-api/milestone/2).

- Added data endpoints for individual details and full lists for
  - stewards ([#29](https://github.com/niemopen/niem-api/issues/29), [#40](https://github.com/niemopen/niem-api/issues/40))
  - models ([#30](https://github.com/niemopen/niem-api/issues/30), [#41](https://github.com/niemopen/niem-api/issues/41))
  - versions ([#31](https://github.com/niemopen/niem-api/issues/31), [#42](https://github.com/niemopen/niem-api/issues/42))
  - namespaces ([#32](https://github.com/niemopen/niem-api/issues/32), [#43](https://github.com/niemopen/niem-api/issues/43))
  - properties ([#33](https://github.com/niemopen/niem-api/issues/33))
  - types ([#34](https://github.com/niemopen/niem-api/issues/34))
  - subproperties ([#35](https://github.com/niemopen/niem-api/issues/35), [#46](https://github.com/niemopen/niem-api/issues/46))
  - facets ([#36](https://github.com/niemopen/niem-api/issues/36), [#47](https://github.com/niemopen/niem-api/issues/47))

## `2.0-alpha01`

Transformations and initial setup milestone: [`2.0-alpha01-transforms`](https://github.com/niemopen/niem-api/milestone/1).

- Added access to transformations from XSD to CMF ([#3](https://github.com/niemopen/niem-api/issues/3)).
- Added access to transformations from CMF to
  - canonical CMF ([#2](https://github.com/niemopen/niem-api/issues/2))
  - XSD ([#4](https://github.com/niemopen/niem-api/issues/4))
  - JSON Schema ([#5](https://github.com/niemopen/niem-api/issues/5))
  - OWL ([#6](https://github.com/niemopen/niem-api/issues/6))
