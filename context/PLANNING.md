
# NIEM One-Year Project Plan

Status: Proposed planning baseline

Scope: Complete current NIEM API functionality first, with immediate priority on subset support, then add model management and related tooling.

## Estimation Basis

Estimates are LLM-assisted engineering person-days. They assume one engineer who understands NIEM, Java/Spring, PostgreSQL, and the existing CMF tool, with an LLM used for code scaffolding, repository exploration, test generation, documentation drafts, repetitive mappings, and review support.

The estimates do not assume that an LLM can make unsupervised decisions about NIEM semantics, security, migration rules, database changes, or production deployment. Human review is required for those areas.

Use the low end when requirements and fixtures are available and the CMF tool is stable. Use the high end when behavior must be inferred from historical tools, external NIEM specifications, or production data.

Calendar duration depends on staffing and review queues. As a rough conversion:

- One engineer: 5 person-days is approximately one working week.
- Two engineers with limited overlap: 8-10 person-days is approximately one working week.
- LLM support reduces implementation and documentation time more than it reduces integration, semantic review, test-data creation, and deployment time.

## Priority And Milestones

The immediate delivery should make subset selection reliable before adding broad write access. Model management should not be opened to users until authentication, authorization, auditability, validation, and rollback behavior are defined.

| Milestone | Outcome | Target sequence | Estimate |
| --- | --- | --- | ---: |
| M0 - Baseline | Reproducible build, dependency inventory, fixtures, acceptance cases, and deployment baseline | Start | 5-10 days |
| M1 - Hardened current API | Updated dependencies, deployment fix, upload/configuration/security hardening, and performance findings addressed | After M0 | 25-50 days |
| M2 - Dependency closure | A reusable, tested recursive dependency resolver for subset and CMF generation | Immediate subset track | 8-15 days |
| M3 - JSON wantlist | Simplified JSON wantlist converts to a complete, valid CMF model | Immediate subset track | 15-25 days |
| M4 - Legacy wantlist | NIEM wantlist 2.0 XML converts to the same CMF pipeline | After M2/M3 | 12-20 days |
| M5 - Subset release | End-to-end subset API, golden fixtures, validation, reports, and documented behavior | After M3/M4 | 10-18 days |
| M6 - Model management foundation | Authenticated users, permissions, audit, lifecycle, and safe write transactions | After M1 | 30-60 days |
| M7 - Model CRUD | Add/edit/delete operations for model structures with validation and conflict handling | After M6 | 35-65 days |
| M8 - Change-request loading | Spreadsheet QA, preview, approval, and transactional application of model changes | After M6/M7 | 20-40 days |
| M9 - Documentation generation | Stable model documentation artifacts generated from the database or CMF | After M7 | 15-30 days |
| M10 - MCP access | A documented MCP surface for safe API discovery and operations | After stable read/write contracts | 12-25 days |
| M11 - NIEM 1.0-2.1 | Defined and tested support for legacy model details, transformations, and endpoints | Discovery first; implementation later | 55-100 days |

The requested current-functionality and subset work is approximately 75-140 person-days including hardening, tests, and release work. With one engineer and LLM support, that is roughly 4-7 calendar months at sustainable capacity. With two engineers, it can fit in approximately 2-4 months if CMF and NIEM semantic decisions are available promptly.

The complete requested program is approximately 220-400 person-days before contingency. A single engineer should not be expected to deliver every item to production quality in one year without reducing scope, accepting deferred quality work, or adding specialist support for security, NIEM standards, deployment, and data operations.

## Phase 1 - Baseline And Current API Completion

Recommended duration: 1-2 months, with subset design work beginning during the baseline.

### M0. Establish The Baseline

Estimate: 5-10 person-days. Confidence: high.

Tasks:

- Record the current root project, CMF submodule commit, Java/Gradle/Spring versions, database schema expectations, deployment image, and active profiles.
- Run and record `./gradlew test`, `./gradlew checkstyleMain checkstyleTest`, and `./gradlew build` where the local database and submodule permit it.
- Separate existing worktree changes from plan-related work. Do not reset the modified CMF submodule or untracked wantlist fixtures.
- Create a small acceptance matrix for transformations, validation, search, migration, and subset output.
- Capture representative NIEM 3, 4, 5, and 6 model fixtures, including cross-namespace dependencies, inheritance, substitutions, augmentations, simple types, facets, and external/utility namespaces.
- Define what "complete subset" means for the first release: selected components, recursive dependencies, cardinality, aliases, references, substitutions, inheritance flattening, datatype flattening, augmentation records, and output format.
- Record expected output comparisons against a known-good CMFTool or SSGT result where available.

Notes:

- The existing tests contain useful CMF, XSD, migration, and NDR fixtures, but search tests are disabled and migration assertions are shallow.
- `wantlist-outline.md` is a useful draft for JSON fields but is not yet a versioned schema or API contract.
- The current untracked `Wantlist-Subset-4.0.xml` fixture should become a named compatibility test rather than the only source of XML behavior.

### M1. Update CMF, CMFTool, And Dependencies

Estimate: 8-15 person-days. Confidence: medium.

Tasks:

- Identify the newly published CMF and CMFTool versions and their required Java, Saxon, XML Resolver, logging, and serialization dependencies.
- Update the `libs/cmftool` submodule to a reviewed commit rather than blindly using the remote branch.
- Reconcile root dependencies with the CMFTool dependency graph, including forced Saxon and XML Resolver versions.
- Update other dependencies and Gradle plugins to stable compatible versions, not simply the newest versions.
- Run dependency vulnerability and license checks, including `npm audit` only if npm tooling is introduced later.
- Regenerate CMF schemas and other bundled resources if the new CMF version changes them.
- Update `Config.cmfVersion`, `Config.cmfUri`, CMFTool metadata, tests, README notes, and checked-in OpenAPI output as needed.
- Test both Gradle development execution and the packaged Docker image.

Notes:

- The root build currently depends on the CMFTool submodule as four Gradle projects.
- The submodule currently contains modified `lib-cmf/src/main/CMF` content and untracked historical JAR files. Dependency upgrade work must first determine whether those are intentional local changes, generated artifacts, or deployment workarounds.
- The deployment symptom may be caused by a missing runtime library, an incorrect Gradle application/distribution configuration, or the Dockerfile copying only the root JAR. Diagnose the packaged image rather than adding arbitrary JARs to the repository.

### M1.1. Fix Packaged Deployment Dependencies

Estimate: 3-7 person-days. Confidence: medium.

Tasks:

- Build the exact artifact used by CI and inspect its runtime dependency contents.
- Run the packaged JAR inside the same Java 25 container family used by deployment.
- Verify CMF, XSD, RDF, JSON Schema, NDR, and XML catalog operations from the packaged artifact.
- Verify that submodule resources and transitive dependencies are present at runtime.
- Fix Gradle packaging, runtime classpath, resource processing, or Dockerfile behavior at the source.
- Add a CI smoke test that starts the packaged application and exercises at least one CMF transformation and one validation endpoint.

Completion criterion: a clean deployment image can execute CMFTool-backed operations without manually copied JARs or host-only classpath assumptions.

### M1.1.1. CMF And CMFTool Integration Issue Register

Track upstream CMF and CMFTool decisions separately from the implementation plan, including normative JSON Schema ordering, prior custom fixes, classpath resources, Javadocs, Java compatibility, GitHub Packages publication, and transform-output review. See [CMF and CMFTool Integration Issues](cmf-cmftool/CMF-CMFTool-issues.md) and [CMFTool Transform Output Review](cmf-cmftool/transform-output-review.md).

Potential standards/documentation follow-up:

- Review whether changes in the CMFTool CMF-to-JSON Schema transform require updates to the NTAC NIEM JSON guidance, including JSON Schema structure, context handling, cardinality representation, `anyOf`/`oneOf` usage, definitions, and ordering expectations.

### M1.2. Address Known Gaps And Risks

Estimate: 12-22 person-days. Confidence: medium.

Tasks:

- Make temporary-file cleanup exception-safe with structured cleanup and explicit handling for Windows/Linux file locks.
- Review all multipart filename handling and sanitize filenames before constructing paths. Preserve the original name only for response labels.
- Review ZIP extraction for path traversal, symlink handling, archive bombs, file count limits, total uncompressed size, and nested archives.
- Bound upload size, request duration, decompression work, and temporary storage.
- Remove or restrict request payload logging, especially for multipart files and production profiles.
- Replace broad CORS mapping with an explicit profile-controlled origin policy.
- Secure Actuator endpoints by limiting public exposure, requiring authentication or a network allowlist, disabling detailed health output in public profiles, and separating deployment health checks from operational metrics.
- Correct profile-specific base URLs, servlet context paths, OpenAPI servers, database settings, and deployment environment variables.
- Fix OpenAPI multipart request-body modeling, default values, enum values, response media types, and inherited Javadocs.
- Review exception mapping, including the generic fallback in `GlobalExceptionHandler`.
- Add regression tests for every fixed risk and document operational configuration without exposing secrets.

Notes:

- `FileUtils.getFilename()` currently calls string replacement without assigning the result, so filename sanitization is ineffective.
- Validators and XML tooling currently have known file-lock cleanup problems.
- The shared configuration logs request payloads and maps CORS broadly, which is unsuitable as an unreviewed production default.
- Actuator currently exposes `health`, `info`, and `metrics`; the endpoint exposure, detailed health group, unauthenticated access, and deployment smoke-test access need an explicit production policy and regression tests.

### M1.3. Performance And Operational Review

Estimate: 8-15 person-days for an initial review and high-value fixes. Confidence: medium.

Tasks:

- Measure startup mass indexing, database query count, lazy-loading behavior, response serialization, and CMF conversion time.
- Review N+1 queries in list, history, CMF, search, and dependency flows.
- Add pagination and hard limits to every collection and relationship endpoint.
- Profile large model transformation and validation inputs, including ZIPs with many schemas.
- Review local Lucene index startup/rebuild strategy and error handling.
- Add timing, memory, upload-size, and failure metrics to the actuator or application telemetry.
- Define acceptable response-time and throughput targets for interactive API calls versus background jobs.
- Identify operations that should become asynchronous before model management and MCP expose them broadly.

Completion criterion: performance findings are measured, prioritized, and either fixed or recorded with an owner and follow-up milestone.

### M1.4. Add Rate Limiting And Abuse Controls

Estimate: 8-15 person-days. Confidence: medium.

Tasks:

- Classify endpoints by cost and abuse risk, including search, file upload, transformation, validation, migration, documentation, and future write operations.
- Define limits by authenticated user, service account, API client, IP address, and deployment environment as appropriate.
- Apply separate limits for request rate, concurrent operations, upload size, decompressed archive size, transformation duration, and generated artifact size.
- Return a consistent `429 Too Many Requests` response with retry guidance and machine-readable error details.
- Decide whether counters are local or shared across instances; use a shared store for production deployments with multiple replicas.
- Add exemptions or higher quotas for trusted internal jobs without bypassing authorization and resource limits.
- Prevent retries from duplicating write operations, imports, spreadsheet applications, or other state-changing jobs.
- Expose rate-limit configuration through safe profile settings rather than hard-coded production-only values.
- Add metrics and logs for accepted, throttled, rejected, and expired requests without logging uploaded payloads.
- Add tests for boundary conditions, concurrent requests, authenticated and anonymous clients, and multi-instance behavior where supported.

Completion criterion: expensive and state-changing endpoints enforce documented quotas and concurrency limits, clients receive consistent throttling responses, and operators can observe and adjust the controls.

### M1.5. Secure Uploaded Archives And User Input

Estimate: 10-20 person-days. Confidence: medium.

Tasks:

- Define one shared upload-security policy for transformations, validation, migration, spreadsheet loading, documentation generation, and future import endpoints.
- Sanitize uploaded filenames before using them in filesystem paths and never trust client-provided directory components, extensions, or archive entry names.
- Prevent ZIP path traversal, absolute-path extraction, symlink escapes, duplicate-entry confusion, nested-archive abuse, archive bombs, and excessive file counts.
- Enforce limits for compressed size, uncompressed size, compression ratio, entry count, nesting depth, filename length, and total temporary-storage consumption.
- Extract archives into isolated temporary directories and verify every resolved destination remains inside the intended directory.
- Reject unexpected file types and validate content signatures where extensions are insufficient.
- Configure XML parsers, XSLT processors, schema validators, and CMF readers to block unsafe external entities, network access, uncontrolled includes, and external resource resolution.
- Validate and normalize user-controlled QNames, URLs, enum values, cardinalities, pagination fields, sort fields, report formats, spreadsheet cells, and model identifiers.
- Prevent spreadsheet formula injection and unsafe content from being written into generated CSV, XLSX, HTML, or documentation artifacts.
- Add security-focused tests using malicious filenames, traversal entries, symlinks, oversized archives, nested archives, malformed XML, external-entity payloads, unsafe URLs, and invalid model references.
- Review all cleanup paths so rejected or failed uploads do not leave sensitive temporary artifacts behind.

Completion criterion: every upload workflow applies the same documented input and archive policy, unsafe inputs fail before expensive processing, and security regression tests cover the known attack classes.

## Phase 2 - Subset Support

Recommended immediate priority. Recommended duration: 2-4 months after or alongside M0/M1.

### S1. Define A Common Wantlist Selection Model

Estimate: 5-10 person-days. Confidence: medium.

Tasks:

- Define a versioned internal request model independent of JSON and XML syntax.
- Define identifiers and resolution rules for steward, model, version, namespace, property, type, facet, and child-property references.
- Define missing-component behavior: fail, warn and omit, or include a placeholder.
- Define whether selections can cross namespaces and whether all selected items must belong to the same NIEM-compatible version.
- Define defaults for element minimum/maximum, attribute usage, aliases, references, JSON property naming, flattening, and substitution groups.
- Define how explicit wantlist cardinality overrides interact with model cardinality.
- Define duplicate, cycle, conflict, and ordering behavior.
- Define a stable JSON Schema and XML compatibility mapping.

Notes:

- The draft JSON outline already identifies steward/model/version, namespaces, preferences, properties, types, and child properties.
- The old XML fixture uses `w:Element`, `w:Type`, and `w:Facet` with `w:isRequested`, `w:isReference`, `w:nillable`, and cardinality-related semantics that need explicit mapping.

### S2. Implement Recursive Dependency Closure

Estimate: 8-15 person-days. Confidence: medium.

Current state:

- `Property.addToCmfModel()` adds its namespace, type, and substitution-group dependency when requested.
- `Type.addToCmfModel()` adds its namespace and type object but leaves base-type and property-association recursion as TODOs.
- `SubpropertyService.addToCmfModel()` handles property associations and augmentation records through a separate path.
- `Facet.addToCmfModel()` adds its datatype and restriction facet.
- `Version.addToCmfModel()` iterates namespaces, properties, and types but does not yet assemble all model basics or augmentation records.

Recommended implementation:

- Add a dedicated dependency/closure service that works from a selected root set and returns a deterministic graph.
- Traverse property type, datatype base, class base, substitution group, subproperty, facet, augmentation, namespace, local terminology, and external/utility dependencies.
- Track visited entity IDs or scoped qualified names to prevent cycles and duplicate output.
- Keep selection provenance so output and diagnostics can distinguish requested components from dependencies.
- Use one closure implementation for search CMF output, wantlist conversion, migration output, and future model export.
- Define whether inherited members are copied, referenced, or flattened based on preferences.
- Sort namespaces, types, properties, associations, and facets deterministically for stable files and tests.

Completion criterion: a component selected from any supported entry point produces a complete, duplicate-free dependency closure with diagnostics and deterministic ordering.

### S3. Transform Simplified JSON Wantlist To CMF

Estimate: 15-25 person-days. Confidence: medium.

Tasks:

- Create a versioned JSON Schema and Java request DTOs for the simplified wantlist format.
- Validate syntax, required identifiers, enums, cardinalities, references, and incompatible preferences before database access.
- Resolve the requested steward/model/version through existing services.
- Resolve properties, types, namespaces, child properties, substitutions, and facets through the database.
- Pass resolved roots and preferences to the common dependency closure service.
- Build CMF namespaces, object/data properties, class types, datatypes, restrictions, facets, property associations, and augmentation records.
- Apply aliases, references, cardinality overrides, nillability, JSON naming, inheritance flattening, datatype flattening, and substitution-group options.
- Produce a CMF 1.0 XML response and, where supported, CMF JSON.
- Return structured diagnostics for unresolved, conflicting, deprecated, or excluded components.
- Add a stable endpoint contract, generated OpenAPI description, and request examples.

Suggested endpoint shape: a multipart or JSON `POST` endpoint that accepts the wantlist and returns CMF, with an explicit output format and optional report. The exact route should be chosen after comparing it with existing `/transforms/models` and `/migration/cmf` conventions.

Acceptance cases:

- One property with its type and namespace.
- One object property with a recursive class hierarchy.
- One type with child properties and nested dependencies.
- A datatype with enumeration and other facets.
- Cross-namespace property, type, and substitution dependencies.
- Augmentation point and augmentation record.
- Duplicate roots and cyclic inheritance/substitution data.
- Missing component and invalid preference diagnostics.

### S4. Transform NIEM Wantlist 2.0 XML To CMF

Estimate: 12-20 person-days. Confidence: low to medium until the exact historical wantlist variants are collected.

Tasks:

- Identify supported wantlist namespace/version variants, including the existing `http://niem.gov/niem/wantlist/2.2` resource.
- Document semantic differences between XML elements, types, facets, reference flags, nillability, and release/product attributes.
- Implement a secure namespace-aware XML parser with bounded input handling.
- Convert XML into the common internal wantlist selection model rather than directly generating CMF.
- Preserve requested versus dependency-selected status and legacy options that cannot be represented exactly.
- Define behavior for unsupported old fields and produce warnings instead of silently dropping them.
- Reuse the JSON wantlist closure, CMF assembly, diagnostics, and output validation.
- Add fixtures for NIEM 3/4/5-era files and malformed/ambiguous XML.

Completion criterion: old XML and new JSON inputs with equivalent selections produce equivalent normalized CMF or equivalent documented diagnostics.

### S5. Validate And Package Subset Output

Estimate: 10-18 person-days. Confidence: medium.

Tasks:

- Validate generated CMF against the bundled CMF 1.0 schema.
- Run model-level structural checks for unresolved QNames, missing namespaces, duplicate components, invalid cardinalities, bad inheritance, and broken augmentation records.
- Optionally transform generated CMF to XSD and validate the resulting schemas with XML Schema and NDR validators.
- Compare generated output with golden CMF fixtures using canonical ordering or semantic comparison rather than fragile whitespace comparisons.
- Return a report containing requested roots, included dependencies, exclusions, warnings, errors, preferences, and source model version.
- Test large subsets for memory and runtime limits.
- Document the supported subset semantics and known limitations in the root README and OpenAPI description.

### S6. Subset Persistence And Reuse

Estimate: 10-20 person-days. Confidence: low to medium. This is recommended if subsets are intended to be saved, edited, or shown in NIEM Toolbox rather than generated only as downloads.

Tasks:

- Decide whether a subset is a transient request, a saved model/version, or a separate first-class entity.
- Map reused source components to `BaseVersionEntity.original` and preserve subset-specific aliases, cardinalities, flattening, and reference choices.
- Define ownership, visibility, lifecycle, and stable identifiers for saved subsets.
- Add save/load/list/delete operations only after permissions and audit rules are defined.
- Prevent source-model edits from silently corrupting or changing a published subset.

## Phase 3 - Model Management Foundation

Recommended duration: months 4-8, after subset contracts and current API hardening are stable.

### MM1. Identity, Authentication, And Permissions

Estimate: 15-30 person-days. Confidence: medium.

Tasks:

- Select the identity provider and authentication protocol used by the API and MCP clients.
- Define users, groups, roles, service accounts, and ownership relationships.
- Define permissions for steward, model, version, namespace, property, type, subproperty, facet, change request, and publication operations.
- Implement authorization at the service layer, not only in controllers.
- Define administrator, steward, contributor, reviewer, and read-only roles.
- Replace fixed audit users with authenticated principals and service-account identifiers.
- Add authorization tests for every write path and cross-steward/model access attempt.

Do not expose model write endpoints before this task has an approved policy and a tested enforcement point.

### MM2. Safe CRUD For Models And Model Content

Estimate: 35-65 person-days. Confidence: medium.

Current state: service-layer `add`, `edit`, and `delete` methods already exist for several entity types, but public controller mappings are mostly commented out and permission checks are incomplete.

Tasks:

- Expose versioned write APIs for steward, model, version, namespace, property, type, subproperty, and facet entities.
- Define create/update/delete DTOs so clients cannot set generated IDs, audit fields, formulas, or unauthorized relationships.
- Validate required fields, scoped uniqueness, QNames, namespace ownership, type/property references, cardinalities, and cycles.
- Make multi-entity operations transactional and define partial-failure behavior.
- Add optimistic locking or another conflict mechanism for concurrent edits.
- Protect published versions from direct mutation; create a new draft or revision instead.
- Make delete behavior explicit for dependent content and historical links.
- Complete service methods that currently contain collision, stewardship, and last-revised-date TODOs.
- Add integration tests using the test schema and negative authorization cases.

### MM3. Draft, Review, Publish, And Version Lifecycle

Estimate: 15-30 person-days. Confidence: medium.

Tasks:

- Define draft, review, approved, published, deprecated, and archived states.
- Define who may transition each state and whether transitions require approval.
- Define immutable published snapshots and how `prev`/`next` links are created.
- Reconcile model versioning with component migration links and subset reuse.
- Update `isPublished`, `isCurrent`, `draft`, `revised`, and related metadata consistently.
- Provide rollback or supersession behavior for failed publication.
- Add audit/event records sufficient to explain every model change.

### MM4. Import, Export, And Reconciliation

Estimate: 20-40 person-days. Confidence: medium.

Tasks:

- Import complete CMF/XSD models into draft database versions.
- Reuse the dependency closure and CMF conversion logic for round-trip export.
- Define merge behavior for new, changed, deleted, renamed, moved, and deprecated components.
- Detect collisions across QNames, namespaces, types, substitutions, and version links.
- Provide dry-run output before committing an import.
- Preserve source provenance and import diagnostics.
- Add round-trip fixtures and semantic diff tests.

## Phase 4 - Change Request Spreadsheets

Recommended duration: months 6-9, after write APIs and lifecycle rules exist.

### CR1. Define The Spreadsheet Contract

Estimate: 5-10 person-days. Confidence: low until representative spreadsheets are available.

Tasks:

- Collect real change request spreadsheets and identify versions, sheets, columns, formulas, comments, merged cells, and naming conventions.
- Define a versioned template and machine-readable field mapping.
- Define supported operations such as add, edit, delete, deprecate, rename, move, change type, change base, change cardinality, add facet, and alter augmentation.
- Define how spreadsheet rows reference components and the target model/version.
- Define error severity and row-level diagnostics.
- Decide whether spreadsheets are an input contract or only a human review format.

### CR2. QA And Dry-Run

Estimate: 10-20 person-days. Confidence: medium.

Tasks:

- Parse spreadsheets with bounded file handling and clear sheet/row/column locations.
- Validate required columns, cell types, enumerations, QNames, formulas, and cross-row dependencies.
- Resolve each row against the selected database version.
- Report duplicates, missing references, conflicting changes, illegal published-version edits, and permission failures.
- Generate a reviewable QA report in JSON, CSV, and spreadsheet-friendly form.
- Provide a dry-run diff without changing the database.

### CR3. Apply Changes Transactionally

Estimate: 10-20 person-days. Confidence: medium.

Tasks:

- Convert validated rows into the same domain commands used by CRUD APIs.
- Apply all compatible changes in a transaction or create a resumable job with explicit commit boundaries.
- Record source spreadsheet, row, user, timestamp, and resulting entity IDs in the audit trail.
- Preserve migration links and subset reuse semantics when components are renamed, moved, or copied.
- Reject or quarantine partial changes according to an approved policy.
- Produce before/after CMF or model diffs and a publication-ready summary.

## Phase 5 - Documentation Generation

Recommended duration: months 7-10, with a small prototype earlier if output requirements are known.

Estimate: 15-30 person-days for an initial stable generator. Confidence: medium.

Tasks:

- Define output audiences and formats: component reference, namespace summary, model overview, dependency diagrams, change history, spreadsheet, HTML, Markdown, or PDF.
- Define whether documentation is generated from database entities, CMF, or both.
- Reuse stable model traversal and deterministic ordering from dependency closure.
- Include definitions, aliases, examples, type/base relationships, child properties, cardinalities, facets, substitutions, augmentations, and provenance.
- Generate versioned artifacts with links back to API routes and source components.
- Add templates and branding without embedding environment-specific URLs.
- Test large models and ensure generated documentation does not trigger N+1 queries.
- Publish generated documentation only for approved/published versions.

Recommended missing subtask: define documentation acceptance examples before implementing templates. The format decision can otherwise consume the estimate repeatedly.

## Phase 6 - MCP Access

Recommended duration: months 9-11 after read and write contracts are stable.

Estimate: 12-25 person-days for a focused MCP adapter; 25-45 person-days if it includes authenticated write workflows, long-running jobs, and approval operations. Confidence: low to medium.

Tasks:

- Decide whether MCP is implemented inside this Spring Boot application or as a separate adapter service.
- Define read-only tools first: search properties/types, retrieve model structure, resolve dependencies, validate wantlists, generate CMF, and inspect reports.
- Define MCP resources for API/OpenAPI documentation, model versions, schemas, and generated artifacts.
- Add authentication, authorization, rate limits, request budgets, and output-size limits for MCP clients.
- Require explicit confirmation for every mutation, publication, spreadsheet application, or destructive operation.
- Expose asynchronous job status rather than blocking MCP requests for large transformations or imports.
- Add structured error, provenance, and diagnostic responses suitable for LLM clients.
- Test prompt-injection-resistant handling of model content and uploaded artifacts.
- Document tool names, parameters, permissions, and compatibility policy.

The first MCP milestone should be read-only. Write-capable MCP tools should follow model-management authorization and approval work, not precede it.

## Phase 7 - NIEM 1.0-2.1 Support

Recommended duration: discovery in months 3-6; implementation only after the legacy scope is bounded.

### N1. Legacy Requirements Discovery

Estimate: 10-15 person-days. Confidence: low.

Tasks:

- Inventory NIEM 1.0, 2.0, 2.1 model artifacts, SSGT wantlists, schemas, catalogs, reference documentation, and expected outputs.
- Identify legacy properties and metadata not represented by current entities or CMF 1.0.
- Document legacy reference properties, augmentations, local terminology, code lists, substitutions, adapters, and schema conventions.
- Identify which legacy behavior can be normalized into current entities and which requires new fields or compatibility tables.
- Define the supported legacy operations: browse, search, transform, validate, subset, migrate, import, export, or only read.
- Produce representative fixtures and a compatibility matrix before committing to implementation.

### N2. Database And Domain Extensions

Estimate: 15-30 person-days. Confidence: low.

Tasks:

- Add only fields and entities justified by the requirements inventory.
- Preserve version-specific semantics without making current NIEM 3+ models ambiguous.
- Define serialization mappings and migration behavior for new legacy fields.
- Update uniqueness rules, repositories, summaries, OpenAPI schemas, and audit history.
- Add data migration scripts for any existing database.

### N3. Legacy Parsing, Transformation, And Validation

Estimate: 20-40 person-days. Confidence: low.

Tasks:

- Parse legacy schemas and wantlists into an explicit compatibility model.
- Generate supported CMF/XSD/subset outputs with documented loss or normalization.
- Add legacy-specific validation and error messages.
- Add round-trip and golden-file tests for each supported legacy version.
- Define deprecation and compatibility policy so new work does not silently alter old outputs.

### N4. Legacy API And Documentation

Estimate: 10-15 person-days. Confidence: medium after N1.

Tasks:

- Add version-aware endpoints or explicit compatibility routes.
- Document unsupported legacy features and conversion caveats.
- Add examples to the API request fixtures and OpenAPI output.
- Provide operational metrics so legacy requests can be measured before further investment.

Do not estimate NIEM 1.0-2.1 as a small compatibility flag. The current code explicitly identifies these versions as incomplete, and the actual cost depends on which historical semantics must be preserved.

## Recommended Missing Work

The following subtasks are not explicit in the request but are needed to make the plan deliverable.

### Requirements And Governance

Estimate: 5-15 person-days initially, then ongoing.

- Define the product owner and decision process for NIEM semantic conflicts.
- Assign owners for API, database, CMF, NDR, security, deployment, and documentation decisions.
- Define release boundaries, compatibility policy, deprecation policy, and support expectations.
- Maintain a decision log for wantlist semantics, subset persistence, legacy support, permissions, and publication.

### API Contract And Compatibility

Estimate: 8-15 person-days initially, then ongoing.

- Version new request/response schemas and avoid changing existing read routes silently.
- Define error schema, diagnostics, pagination, media types, and asynchronous job responses.
- Regenerate and review OpenAPI as part of CI rather than treating `docs/openapi.json` as an occasional artifact.
- Add contract tests for clients such as NIEM Toolbox and future MCP adapters.

### Data Integrity And Database Operations

Estimate: 15-30 person-days.

- Add schema migration tooling and a policy for production database changes.
- Define backup, restore, test-data refresh, and index rebuild procedures.
- Add database constraints and validation for cycles, orphaned dependencies, duplicate revisions, and invalid publication states.
- Plan data repair tools for existing model inconsistencies before enabling writes.
- Define how audit history and Envers data are retained and queried.

### Asynchronous Jobs And Storage

Estimate: 12-25 person-days.

- Move large transform, validation, import, spreadsheet, documentation, and MCP operations to jobs when they exceed interactive limits.
- Add job status, cancellation, retry, expiration, and artifact retention behavior.
- Define temporary and durable artifact storage, quotas, and cleanup.
- Prevent duplicate submissions and unsafe retries for write operations.

### Security And Supply Chain

Estimate: 10-20 person-days beyond authentication implementation.

- Threat-model uploads, ZIPs, XML parsers, XSLT, CMF input, spreadsheet formulas, and generated artifacts.
- Configure XML external entity and external resource restrictions.
- Scan dependencies and container images in CI.
- Define secret handling, log redaction, network policy, and production CORS.
- Add security regression tests and a vulnerability response process.

### Observability And Supportability

Estimate: 8-15 person-days.

- Add correlation IDs and structured logs.
- Record operation, model/version, user/service account, duration, result, and artifact identifiers without logging payload contents.
- Add metrics for dependency closure size, transformation time, validation failures, import rows, authorization denials, and cleanup failures.
- Add health checks for database, CMFTool resources, storage, and Lucene indexes.
- Define alert thresholds and operational runbooks.

### Test And Fixture Expansion

Estimate: 15-30 person-days spread across the plan.

- Re-enable and repair disabled search tests.
- Replace migration smoke assertions with semantic output and report assertions.
- Add property-based or generated tests for graph cycles, duplicate dependencies, cardinality bounds, and QName resolution.
- Add integration tests for packaged Docker execution and profile-specific configuration.
- Add performance fixtures for a full NIEM model and a large community model.
- Add security fixtures for malicious filenames, archives, XML, spreadsheets, and malformed CMF.

## Suggested One-Year Sequence

This sequence is a planning baseline, not a fixed calendar commitment.

| Period | Primary work | Exit milestone |
| --- | --- | --- |
| Months 1-2 | M0 baseline, dependency update, deployment fix, known-risk hardening, subset contract, dependency closure | M1 and M2 |
| Months 3-4 | JSON wantlist, CMF assembly, output validation, subset persistence decision, current API test expansion | M3 and initial M5 |
| Months 5-6 | NIEM wantlist 2.0 XML, end-to-end subset release, performance fixes, legacy requirements discovery | M4, M5, and N1 |
| Months 7-8 | Authentication, permissions, audit, lifecycle, DTOs, safe CRUD foundation | M6 |
| Months 9-10 | Model CRUD completion, import/export, spreadsheet QA and dry-run, documentation prototype | M7, CR1, CR2, and initial M9 |
| Months 11-12 | Transactional spreadsheet apply, documentation release, read-only MCP, prioritized NIEM 1.0-2.1 implementation slice | M8, M9, M10, and selected N2/N3 work |

If subset support slips, defer MCP and legacy implementation rather than reducing subset validation and security. If model management is the primary business milestone, defer broad NIEM 1.0-2.1 support until the legacy requirements inventory is complete.

## Potential Task - Offline NIEM Toolbox Deployment

Status: Optional and not yet committed to the one-year sequence

Estimate: 25-50 person-days for API/database packaging and backend integration in this repository, plus 10-25 person-days for NIEM Toolbox frontend integration. Confidence: low until the offline requirements and frontend repository are assessed.

The goal would be to allow NIEM Toolbox to run without an internet connection by packaging and running the database and NIEM API locally. This is a cross-repository task; the frontend work is not represented in this repository's current source tree.

Tasks:

- Clarify the offline definition: fully air-gapped operation, localhost-only operation, or operation with periodic synchronization.
- Inventory every frontend dependency on remote API URLs, authentication providers, CDNs, documentation, model resources, telemetry, update checks, and external links.
- Define the supported local installation targets, such as Windows, macOS, Linux, Docker Desktop, or an embedded distribution.
- Package a local PostgreSQL database with an initialization, upgrade, backup, and reset workflow suitable for non-developer users.
- Package the API, CMFTool runtime dependencies, validation resources, model data, and Lucene indexes without relying on internet access at startup.
- Provide a local configuration profile with safe base URLs, CORS behavior, storage paths, logging, resource limits, and no external-resource assumptions.
- Decide whether the local database is preloaded with NIEM reference models, seeded on first run, or populated through an import/download package.
- Define offline model-data update and synchronization behavior if users need newer NIEM or community models later.
- Ensure XML, XSLT, CMF, schema, catalog, and documentation workflows resolve required resources locally.
- Add a local health-check and startup diagnostic that clearly identifies database, API, index, model-data, and port failures.
- Define local authentication and permissions behavior if model management is enabled offline.
- Add an installer, compose file, desktop launcher, or other distribution mechanism and document upgrade/uninstall behavior.
- Test a clean machine with network access disabled, including first startup, model search, subset generation, transformation, validation, and artifact export.
- Coordinate frontend changes in the NIEM Toolbox repository and add an end-to-end offline acceptance test.

Risks and decisions:

- A local database increases installation, backup, upgrade, and support complexity compared with a hosted API.
- Bundled model data and indexes increase distribution size and may require a data licensing review.
- Any hidden remote font, JavaScript, telemetry, authentication, update, or schema dependency will break true air-gapped operation.
- Offline write access requires an explicit conflict and synchronization strategy if local changes may later be uploaded.
- The API's current Docker and CI packaging should be tested before designing a user-facing local distribution.

Suggested milestone: an offline proof of concept that starts PostgreSQL and the API from a clean installation with networking disabled, loads a small reference dataset, and completes a representative Toolbox subset workflow. Do not commit to full offline support until this proof of concept and the requirements clarification are complete.

## Spreadsheet Planning Fields

The Gantt spreadsheet should include at least these columns so estimates remain actionable:

- Work breakdown ID.
- Parent task and subtask name.
- Description and completion criterion.
- Estimate low, high, and planning value in person-days.
- Confidence.
- Dependencies and predecessor IDs.
- Owner or required expertise.
- Planned start and finish.
- Milestone or deliverable.
- Test/acceptance artifact.
- Risk and contingency.
- Actual effort and status.

Recommended planning value is the midpoint rounded up, with contingency tracked separately rather than hidden in every estimate. For the initial subset release, add 20-30 percent contingency for legacy format semantics, CMF tool behavior, and fixture discovery.

## Immediate Next Steps

The next implementation planning cycle should produce these concrete artifacts before substantial subset coding:

- A versioned JSON wantlist schema and example.
- A normalized internal wantlist model shared by JSON and XML adapters.
- A dependency closure design with cycle and duplicate handling.
- A CMF subset acceptance fixture containing cross-namespace, inheritance, substitutions, facets, and augmentation.
- A decision on whether generated subsets are transient files or persisted model versions.
- A deployment reproduction for the CMFTool missing-dependency issue.
- A prioritized M1 risk-fix list with security-impact labels.
