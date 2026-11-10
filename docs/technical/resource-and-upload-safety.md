
# Resource And Upload Safety

## Untrusted Inputs

Uploaded filenames, ZIP archives, XML, XSLT, CMF, XSD, spreadsheets, and related report inputs are untrusted. New or changed workflows must preserve validation, path safety, cleanup, external-resource restrictions, and bounded resource use.

## File Handling

- Multipart uploads use request-body parts and operation controls remain separate query parameters.
- Transform, migration, and validation flows use temporary paths for uploaded artifacts.
- ZIP extraction must prevent unsafe paths, enforce archive and output limits, and avoid uncontrolled expansion.
- XML and XSLT processing must restrict external resources to approved local or bundled resources.
- Temporary files must be cleaned up on success and failure paths. Some validators and XML tooling can retain file locks, so cleanup behavior requires explicit testing.
- Filenames must be validated and normalized before they are used for storage or response headers.

## Application Controls

Request logging currently includes query strings and payloads up to 64,000 characters. API content is public data; logging changes should therefore focus on bounded payload volume, log noise, and operational cost for multipart and archive requests.

Authentication and authorization are not enabled in the current application. CORS is broadly mapped, and audit users are not derived from an authenticated security context. These are important constraints before exposing model-management writes or broad QA operations.

Actuator, exception handling, forwarded headers, cache headers, upload limits, archive limits, and asynchronous operation limits require deployment-aware review before expensive workflows are exposed broadly.

## Verification

See [Testing](testing.md) for current validation and negative checks and [Development And Operations](development-and-operations.md) for environment and deployment controls.
