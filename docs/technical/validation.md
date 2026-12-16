
# Validation

## Validation Services And Routes

- `POST /v2/validation/schemas/xml` validates one XSD or an XSD ZIP.
- `POST /v2/validation/instances/xml` validates XML instances against XSD input.
- `POST /v2/validation/xml-catalog` validates an XML catalog.
- `POST /v2/validation/cmf/xml` validates CMF XML against bundled CMF schemas.
- `POST /v2/validation/message-catalog` validates NIEM 3 MPD or NIEM 5 IEPD catalogs.
- `POST /v2/validation/message-specification` validates a message specification or IEPD ZIP, including catalogs, schemas, XML catalogs, and NDR rules.
- `POST /v2/validation/schemas/ndr` validates XSD input against NDR rules.

The application also contains hidden or incomplete routes for JSON Schema, JSON instances, CMF NDR, CMF QA, schema QA, property QA, and type QA. These are not treated as supported public workflows until their contracts and behavior are implemented.

## XML And Schema Validation

`XmlValidationService` performs XML instance, XML Schema, and XML catalog validation using JAXP and custom node/error mapping. The validation flow supports single XSD files and XSD ZIP inputs.

`NiemValidationService` selects bundled schemas for CMF and NIEM message catalogs and composes the multi-step message specification validation flow.

XML parsing rejects DTD declarations, external entity expansion, and external DTD loading. XML Schema imports and includes are restricted to local `file:` resources and packaged `jar:file:` resources. During ZIP validation, imported `file:` resources must also remain below the extracted archive root, including after symlink resolution. Multipart validation accepts only the documented XSD and ZIP formats; ZIP inputs must contain at least one XSD schema. Temporary upload, extraction, stylesheet, SVRL, generated-catalog, and effective-catalog resources are removed on completion or failure. Generated catalog files use the managed temporary-file prefix so their cleanup cannot be bypassed by the safety guard in `FileUtils`.

All supported multipart validation routes reject missing or empty uploads with a client error. Malformed ZIP uploads are also reported as client errors rather than leaking archive-parser exceptions.

XML validation permits standard catalog DOCTYPE declarations without resolving their external DTDs. External entity and external-resource access remains disabled.

The same protected SAX source is used for XML instance and catalog validation, so external DTD references are not fetched during schema-backed validation.

## NDR Validation

`NdrValidationService` precompiles bundled Saxon XSL validators for NDR 3.0, 4.0, 5.0, and the official NDR 6.0 REF/EXT/SUB targets. Schema metadata lookup is namespace-aware: unqualified XML Schema attributes and NIEM 3-5 or NIEM 6 conformance-target attributes are read by their namespace contract rather than by local name alone.

NDR results are parsed from SVRL into `Test` and `TestResult` objects, with XPath-derived entity locations where possible. SVRL location expressions preserve namespace URI predicates, decode XML attribute entities, and normalize XPath 2.0 wildcard name tests for the JAXP XPath evaluator without treating URI punctuation as a pattern. Compiled stylesheets are shared as immutable Saxon executables, while each request creates its own transformer. Validation results default to JSON and can be returned as CSV after common duplicate-test and duplicate-result normalization.

Before executing a stylesheet, NDR validation classifies each schema's `conformanceTargets` attribute. Missing, malformed, unknown, ambiguous, recognized-but-unsupported, and recognized targets without a bundled stylesheet are all retained as schema-specific diagnostics. They are not silently treated as successful validation. Missing, malformed, unknown, ambiguous, and unavailable rule-set cases use `evaluationState: insufficient_info` with an unset result status; they identify schemas that need review without asserting that the schema necessarily violates an NDR rule. Recognized NDR 3.0-5.0 Reference and Extension targets and NDR 6.0 Reference, Extension, and Subset targets select their corresponding bundled stylesheets. NDR 6.0 Message targets are identified but remain unsupported because no separate bundled message-target stylesheet exists. A supported NDR target combined with another malformed or unsupported NDR target is treated as inconsistent metadata and is not evaluated; unrelated non-NDR targets may still coexist with one supported NDR target.

NDR 6 uses the official NIEM Open generated NDR 6.0 rule artifacts and their native rule identifiers. NDR 3 contains the deliberate rule adjustments listed below.

### NDR 6 rule source

The official NIEM Open Project repository is [niemopen/niem-naming-design-rules](https://github.com/niemopen/niem-naming-design-rules). NDR 6.0 is an approved OASIS Standard; the [OASIS NDR 6.0 documents](https://docs.oasis-open.org/niemopen/ndr/v6.0/os/) are normative when the generated artifacts and specification differ.

The repository's machine-readable NDR 6 rule set is under [`sch/`](https://github.com/niemopen/niem-naming-design-rules/tree/main/sch). The generated stylesheets to use when replacing the bundled resources are:

- [`refTarget-6.0.xsl`](https://github.com/niemopen/niem-naming-design-rules/blob/main/sch/refTarget-6.0.xsl) and [`refTarget-6.0.sch`](https://github.com/niemopen/niem-naming-design-rules/blob/main/sch/refTarget-6.0.sch) for reference schema documents.
- [`extTarget-6.0.xsl`](https://github.com/niemopen/niem-naming-design-rules/blob/main/sch/extTarget-6.0.xsl) and [`extTarget-6.0.sch`](https://github.com/niemopen/niem-naming-design-rules/blob/main/sch/extTarget-6.0.sch) for extension schema documents.
- [`subTarget-6.0.xsl`](https://github.com/niemopen/niem-naming-design-rules/blob/main/sch/subTarget-6.0.xsl) and [`subTarget-6.0.sch`](https://github.com/niemopen/niem-naming-design-rules/blob/main/sch/subTarget-6.0.sch) for subset schema documents.

The `.sch` files are assembled from the common source in [`sch/src`](https://github.com/niemopen/niem-naming-design-rules/tree/main/sch/src) and the individual rule files in [`sch/rule`](https://github.com/niemopen/niem-naming-design-rules/tree/main/sch/rule). The `.xsl` files are the compiled Schematron artifacts with their includes resolved. The source revision must be pinned when these files are imported so that the bundled rule resources and native NDR 6 rule identifiers remain reproducible. The current repository also contains `ndr-functions.xsl` under `sch/src`, which is the source for the catalog-dependent NDR functions.

The repository documents reference, extension, and subset as the three NDR 6 XSD conformance targets. Message-target requests are not selected because the official generated artifact set does not provide a separate NDR 6 message-target stylesheet.

For NDR 3.0, the following rules are disabled because they were configured to always throw errors in the older rule set and were later changed to text rules in NDR 4.0:

- Rule 4-3: Schema is CTAS-conformant.
- Rule 7-1: Document is an XML document.
- Rule 7-2: Document uses XML namespaces properly.
- Rule 7-3: Document is a schema document.
- Rule 9-83: Target namespace is absolute URI.

## Maintaining NDR Stylesheets

NDR Schematron rules are converted to SVRL XSLT stylesheets using `src/main/resources/validation/schematron/iso-schematron-xslt2/iso_svrl_for_xslt2.xsl` and the corresponding NDR function stylesheet.

The conversion process is:

- Obtain the authoritative NDR Schematron rules and associated function stylesheet.
- Apply `iso_svrl_for_xslt2.xsl` with an XSLT 2.0 processor such as Saxon.
- Add the versioned `ndr-functions-#.#.xsl` include to the generated stylesheet.
- Review the generated rule behavior and update the bundled resources and focused validation tests together.

### SCHEval relationship

The API does not directly reuse the CMFTool's `SCHEval` command-line wrapper. SCHEval's line-oriented formatter intentionally reduces SVRL to messages and does not preserve the API's native rule IDs, rule metadata, statuses, severities, entity locations, runtime information, or the structured `Test`/`TestResult` fields exposed by the JSON and CSV contracts. The API must continue to parse SVRL itself so those report fields remain compatible.

The API does leverage the evaluation model used by SCHEval: Saxon HE, compiled XSLT from ISO Schematron, a fresh transformer for each validation, and the `$xml-catalog` parameter used by the NDR function library. The API compiles each bundled stylesheet once and reuses the immutable executable, rather than recompiling Schematron for every uploaded schema. This preserves the API's structured output while avoiding repeated compilation overhead.

### Catalog handling

Catalog-aware NDR execution preserves the existing upload protections. The behavior is:

- A schema ZIP may omit an XML catalog. Rather than changing the official NDR function library to add a second resolution algorithm, the API should build a temporary archive-local catalog from the discovered XSDs. The generated `catalog:uri` entries map each schema target namespace to its local file. This lets the unchanged NDR functions use the same `$xml-catalog` contract whether the package supplied a catalog or not.
- The generated catalog should honor the package's relative `xs:import` and `xs:include` relationships while building and checking mappings. A relative schema location is resolved against its containing schema, and the loaded document must remain inside the extracted archive and have the expected target namespace. This preserves normal XSD behavior without allowing the XSLT `doc()` calls to follow arbitrary absolute or network locations.
- When a package supplies a catalog, NDR validation builds a temporary effective catalog that preserves its mappings and appends generated archive mappings only for namespaces not covered by the supplied catalog or reachable local `nextCatalog` files. A supplied mapping takes precedence and is never silently replaced, including when its target later fails archive validation. Ambiguous namespace mappings or a supplied mapping whose target has the wrong namespace should be reported as catalog diagnostics and should prevent only the affected NDR dependency from being evaluated.
- If neither an allowed schema location nor a catalog mapping can resolve a required cross-namespace component, the API must not report that condition as an NDR rule failure. It should record the affected test or result as having insufficient information because the submitted artifact did not provide enough information. In the existing report model, the compatible representation is a test with `ran: false` and an unset result status, with a message such as `NDR validation was not evaluated because namespace ... could not be resolved`. The result must not use `Status.error`, `Status.warning`, or a failed-rule status, and it must not count as a conformance failure.
- When a ZIP provides a catalog, the API passes its parsed document as `$xml-catalog` and restricts every catalog target to the extracted archive. Network URLs, absolute paths, traversal outside the archive, and other external resources remain disallowed.
- One selected top-level catalog is the entry point. Its `catalog:uri` mappings are searched in document order, and `catalog:nextCatalog` entries are followed recursively. Relative `@catalog` and `@uri` values resolve relative to the catalog that contains them, so a linked catalog may itself link to additional catalogs. Cycles, missing links, malformed linked catalogs, and targets outside the archive are rejected or reported as bounded validation diagnostics.
- The XML catalog itself is parsed with external entity and external DTD access disabled. Supporting `nextCatalog` does not enable arbitrary URI resolution; it only expands the explicitly allowed, archive-local catalog graph.

This optional-catalog behavior is required for compatibility with schema ZIPs that do not include catalogs while still supporting the catalog layout used by NIEM packages. The ZIP validator selects the unique `xml-catalog.xml` entry as the top-level catalog; standalone XSD validation generates an archive-local catalog when one is not supplied.

The NDR function library currently honors `catalog:uri` and recursively follows `catalog:nextCatalog`; it does not implement every OASIS Catalog feature such as rewrite and delegate entries. The archive preflight and generated-catalog implementation must document that supported subset explicitly rather than implying that structural catalog validation makes every OASIS feature effective for NDR.

### Resolution and catalog endpoints

Two related endpoint capabilities would make this behavior useful outside NDR validation:

- Catalog generation should be exposed as a resource-creation operation at `POST /v2/xml-catalog`, consistent with future create operations for stewards, models, and related resources, rather than as a child of the validation route. It should accept an XSD ZIP and return only the generated XML catalog, not a replacement ZIP. A single XSD is intentionally not supported because a catalog containing one schema is generally not useful for the intended archive workflow. The response should use `Content-Disposition` with `xml-catalog.xml` as the download filename and include an `X-XML-Catalog-Path` response header containing the intended archive-relative path.
- The generation request should accept an optional string parameter such as `catalogPath`. It must be a safe archive-relative POSIX path and identifies the location where the returned catalog is intended to be stored. When omitted, the service should choose the nearest meaningful common parent directory of the schemas (for example, `xsd/`, `niem/`, or another directory containing the schemas); if that cannot be determined, it should use the archive root. Catalog `@uri` values are then calculated relative to that intended catalog location.
- The XML catalog validation endpoint continues accepting a single catalog for structural validation and additionally accepts a ZIP containing schemas and a catalog. The ZIP form performs structural validation first, then verifies reachable catalog targets, recursively follows `nextCatalog`, detects cycles, enforces archive containment, and compares mapped schema target namespaces. This is the appropriate form for checking relative paths; a standalone catalog has no trustworthy archive root against which to check them.

The ZIP verification operation should not require every XSD to appear in a catalog. It should produce informational coverage results for archive schemas not reachable through catalog mappings, while reserving errors for malformed catalogs, unsafe paths, missing explicitly referenced targets, invalid linked catalogs, and namespace mismatches. Schemas reached through relative schema locations remain valid even when they are not catalog entries.

### Evaluation metadata

The current boolean `ran` field does not distinguish a not-applicable test, a test that could not be evaluated because information was missing, an evaluation blocked by policy, and an execution error. A compatible report revision should retain `ran` for existing clients and add machine-readable metadata, including an `evaluationState` enum with `evaluated`, `insufficient_info`, `blocked`, `not_applicable`, and `execution_error`, plus namespaced reason codes. XML Catalog reasons should begin with `xml_catalog_`; NIEM MPD/IEPD message-catalog reasons should begin with `message_catalog_`.

The state meanings should be explicit:

- `evaluated`: the check ran to completion and produced a result.
- `insufficient_info`: the check could not run because required input or dependency information was unavailable. This is the state for a missing archive, missing optional XML catalog, or unresolved namespace caused by insufficient supplied resources.
- `blocked`: the check was prevented by an enforced security or policy boundary, such as an external URL, archive escape, unsafe path, or unsupported resource access. This is not the same as an NDR rule failure.
- `not_applicable`: validation policy intentionally excluded the check, such as excluding reserved NIEM utility schemas.
- `execution_error`: the evaluator unexpectedly failed after the required inputs and permissions were available.

An unresolved dependency should use `evaluationState: insufficient_info`, an XML Catalog reason such as `xml_catalog_unresolved_namespace`, and an unset result status. It must not be represented as a rule failure. A blocked external or unsafe target should use `evaluationState: blocked` and a reason such as `xml_catalog_external_target` or `xml_catalog_archive_escape`. In contrast, an informational catalog-coverage result for an XSD not listed in a supplied XML catalog should use `evaluationState: evaluated`, an informational status, and `reasonCode: xml_catalog_schema_omission`. A missing NIEM message catalog is a separate condition such as `message_catalog_missing`; it must not use an XML Catalog reason code. This gives clients a reliable way to distinguish unknown conformance from actual NDR findings without parsing human-readable messages.

Report error, warning, info, and passed counters include only evaluated results and execution errors. Results with `insufficient_info`, `blocked`, or `not_applicable` states are retained for diagnostics but use an unset status and do not count as conformance findings. The legacy `ran` field remains false for all non-evaluated states, including execution errors.

For standalone XML catalog validation, the report should include the complete planned test set even though no XSD or ZIP was supplied. The structural test runs normally. Archive-dependent tests should be returned with `ran: false`, `evaluationState: insufficient_info`, `status: unset`, and explicit XML Catalog reasons, for example:

- `xml_catalog_target_resolution` with `xml_catalog_unavailable`.
- `xml_catalog_next_catalog_resolution` with `xml_catalog_unavailable`.
- `xml_catalog_schema_namespace_matching` with `xml_catalog_unavailable`.
- `xml_catalog_schema_coverage` with `xml_catalog_unavailable`.

These rows describe checks that were unavailable because the request omitted the additional files; they are not warnings, errors, or evidence that the catalog is invalid. A ZIP request can evaluate those tests against its archive. An informational `xml_catalog_schema_omission` result should then be emitted for each archive XSD that is not reachable through the supplied catalog, without making that omission a warning or error.

### XML catalog validation scope

The `POST /v2/validation/xml-catalog` route validates a standalone catalog's structure against the bundled OASIS catalog schema and accepts an archive form that dereferences supported archive-local `catalog:uri` and `catalog:nextCatalog` targets. Catalog generation is separate at `POST /v2/xml-catalog`.

Within the message-specification validation flow, each discovered `xml-catalog.xml` is structurally validated before NDR validation. That ordering should be retained, followed by a separate archive-local catalog preflight before the catalog is supplied to NDR. The preflight should resolve the selected top-level catalog, recursively inspect reachable `nextCatalog` files, validate their safe paths, and check the targets needed for namespace resolution. Malformed XML Catalog syntax or an unsafe explicitly supplied path is an input/catalog error; a missing optional mapping or schema needed only by a rule is instead an insufficient-information result. The latter must not be converted into an NDR rule failure.

The catalog validator should not require every schema in an archive to appear in a catalog. Catalogs map identifiers to resources; schemas may be unused, may be reached through another schema's relative `schemaLocation`, or may be loaded only when a rule needs them. Unreferenced schemas can be reported by a separate package-completeness or unused-resource check if that contract is desired, but they are not XML Catalog structural errors. Conversely, every catalog entry that is reachable and relevant to the selected validation should be checked during archive preflight; entries that are syntactically valid but unused need not make the package fail solely because they are unused.

For command-line conversion with Saxon:

```bash
java net.sf.saxon.Transform -s:source -xsl:stylesheet -o:output
```

## Validation Evidence And Limits

Focused Java and HTTP tests cover CMF, XML, XSD, message-catalog, NDR, invalid-input, JSON, and CSV behavior to varying degrees. SAX diagnostics preserve the original validation error even when a parser supplies no system ID. Catalog target resolution is limited to the documented archive-local XML Catalog subset.

Uploaded files and XML resources are untrusted input. Validation must preserve path safety, temporary-file cleanup, archive limits, and external-resource restrictions described in [Resource And Upload Safety](resource-and-upload-safety.md).
