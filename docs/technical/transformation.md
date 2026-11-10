
# Transformation

## Route And Formats

`POST /v2/transforms/models` accepts multipart form data with `from`, `to`, and `file` fields.

Supported input kinds are XSD and CMF. Supported output kinds are CMF, XSD, RDF/Turtle, and JSON Schema.

XSD input may be a single `.xsd` file or a ZIP containing schemas and matching XML catalogs. XSD output is a single file for single-XSD input and a ZIP for ZIP input.

## Processing Flow

`TransformService` validates the uploaded extension, stores input in temporary paths, loads XSD or CMF content into a CMF model, and delegates output generation to CMFTool writers. XSD ZIP input is unpacked and all XSD files plus matching XML catalogs are loaded.

XSD output is post-processed to repair known formatting, import, element-name, namespace-prefix, and conformance-target issues. Output changes that affect generated components, namespaces, ordering, or contract behavior require fixture review.

`CmfUtils` accepts only the configured CMF URI and supported XML/CMF extensions. It writes CMF XML through CMFTool and derives CMF JSON by moving namespace declarations into an `@context` object.

## Compatibility And Evidence

The configured CMF version and URI are defined by application configuration and must remain aligned with validation resources and CMFTool behavior. Focused transformation tests cover CMF, XSD, RDF, JSON Schema, ZIP output, invalid CMF, and extension checking. HTTP golden checks additionally verify multipart binding, response headers, packaged resources, and deployed serialization.

See [Resource And Upload Safety](resource-and-upload-safety.md) for input and temporary-file constraints and [Testing](testing.md) for focused commands and current output limitations.
