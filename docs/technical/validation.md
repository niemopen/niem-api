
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

`NdrValidationService` precompiles bundled Saxon XSL validators for NDR 3.0, 4.0, 5.0, and 6.0 REF/EXT targets plus NDR 6.0 MSG/SUB targets.

NDR results are parsed from SVRL into `Test` and `TestResult` objects, with XPath-derived entity locations where possible. Compiled stylesheets are shared as immutable Saxon executables, while each request creates its own transformer. Validation results default to JSON and can be returned as CSV after common duplicate-test and duplicate-result normalization.

NDR 6 currently uses an older NDR 5-based rule set with a rule-number mapping file rather than the latest PSD01 rules. NDR 3 contains the deliberate rule adjustments listed below.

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
