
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

XML parsing rejects DTD declarations, external entity expansion, and external DTD loading. XML
Schema imports and includes are restricted to local `file:` resources and packaged `jar:file:`
resources. Multipart validation accepts only the documented XSD and ZIP formats; ZIP inputs must
contain at least one XSD schema. Temporary upload, extraction, stylesheet, and SVRL resources are
removed on completion or failure.

All supported multipart validation routes reject missing or empty uploads with a client error. Malformed ZIP uploads are also reported as client errors rather than leaking archive-parser exceptions.

XML validation permits standard catalog DOCTYPE declarations without resolving their external DTDs. External entity and external-resource access remains disabled.

The same protected SAX source is used for XML instance and catalog validation, so external DTD references are not fetched during schema-backed validation.

## NDR Validation

`NdrValidationService` precompiles bundled Saxon XSL validators for NDR 3.0, 4.0, 5.0, and the official NDR 6.0 REF/EXT/SUB targets.

NDR results are parsed from SVRL into `Test` and `TestResult` objects, with XPath-derived entity locations where possible. Compiled stylesheets are shared as immutable Saxon executables, while each request creates its own transformer. Validation results default to JSON and can be returned as CSV after common duplicate-test and duplicate-result normalization.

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

NDR Schematron rules are converted to SVRL XSLT stylesheets using `src/main/resources/validation/ndr/iso_svrl_for_xslt2.xsl` and the corresponding NDR function stylesheet.

The conversion process is:

- Obtain the authoritative NDR Schematron rules and associated function stylesheet.
- Apply `iso_svrl_for_xslt2.xsl` with an XSLT 2.0 processor such as Saxon.
- Add the versioned `ndr-functions-#.#.xsl` include to the generated stylesheet.
- Review the generated rule behavior and update the bundled resources and focused validation tests together.

For command-line conversion with Saxon:

```bash
java net.sf.saxon.Transform -s:source -xsl:stylesheet -o:output
```

## Validation Evidence And Limits

Focused Java and HTTP tests cover CMF, XML, XSD, message-catalog, NDR, invalid-input, JSON, and CSV behavior to varying degrees. SAX diagnostics preserve the original validation error even when a parser supplies no system ID. Catalog target resolution remains incomplete because the current route validates catalog structure without resolving referenced artifacts.

Uploaded files and XML resources are untrusted input. Validation must preserve path safety, temporary-file cleanup, archive limits, and external-resource restrictions described in [Resource And Upload Safety](resource-and-upload-safety.md).
