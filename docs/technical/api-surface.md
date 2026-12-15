
# API Surface

## Base Behavior

Normal application routes are under the `/v2` servlet context. The default development base URL is `http://localhost:8080/v2`; profile-specific public URLs are configured separately.

The checked-in `docs/openapi.json` and the generated SpringDoc description are the detailed API contract sources. This document provides route-family orientation only.

## Application And Metadata

- `GET /version` returns API version information.
- `GET /version/cmf` returns configured CMF version information.
- `GET /version/cmftool` returns configured CMFTool version information.

## Entity Browsing

- `/stewards` lists, retrieves, and counts stewards.
- `/stewards/{stewardKey}/models` lists, retrieves, and counts models. Model lookup supports `*` as a wildcard for all models.
- `/stewards/{stewardKey}/models/{modelKey}/versions` lists and counts versions, retrieves current/previous/next/history relationships, and exposes version CMF output.
- Version routes expose namespaces, properties, types, subproperties, and facets with list, count, relationship, navigation, history, and selected CMF operations.
- Property routes include keyword search and substitution-group lookups.
- Type routes include base/child relationships, augmentation points, augmentations, augmented types, and usages.
- Subproperty routes identify type/property associations and can return property-association or augmentation CMF representations.

## Search

- `GET /search/properties` searches property entities.
- `GET /search/properties/formats/cmf` returns matching properties as CMF JSON or XML.
- `GET /search/types` searches type entities.
- `GET /search/types/formats/cmf` returns matching types as CMF JSON or XML.
- Hidden `GET /search/index` manually triggers a mass index rebuild.

Property search supports NIEM version, token, substring, prefix, type, abstract/element, namespace category, sort order, and page filters. Type search supports NIEM version, token, substring, prefix, category, namespace category, sort order, and page filters. Search is limited to 100 results, returns `204 No Content` when there are no hits, and emits `X-Total-Count` plus page-navigation headers. Steward and model search filters remain incomplete.

## Pagination

Paginated JSON responses use Spring Data's stable `PagedModel` shape with `content` and a `page` object containing `size`, `totalElements`, `totalPages`, and zero-based `number`. Responses do not expose the internal `PageImpl` fields such as `pageable`, `offset`, or `unpaged`.

The `page`, `size`, and repeated `sort` query parameters remain supported. Default sort orders are explicit in the generated OpenAPI contract. Search defaults to `rank_qname`; version-wide properties and types sort by namespace rank, prefix, and name; namespace-scoped properties and types sort by name; facets and type usages use their documented namespace, type, category, value, definition, or property-name ordering. Explicit request sort values override browse defaults.

CMF endpoints that internally page results preserve their CMF response format and pagination headers while using the same deterministic default ordering.

## Transform, Migration, QA, And Validation

- `POST /transforms/models` accepts XSD or CMF multipart input and returns CMF, XSD, RDF/Turtle, or JSON Schema output.
- `POST /xml-catalog` creates an XML Catalog from an XSD ZIP and returns the catalog with its intended archive-relative path in a response header.
- `POST /migration/cmf` accepts a CMF multipart file and returns migrated CMF with JSON and CSV migration reports in a ZIP.
- `GET /qa/rules` lists the model-QA rule catalog.
- `POST /qa/runs` executes selected read-only QA rules and returns JSON or CSV reports.
- Validation routes cover XML instances, XML Schemas, XML catalogs, CMF XML, message catalogs, message specifications, and NDR checks.

See [Transformation](transformation.md), [Migration](migration.md), [Validation](validation.md), and [Model QA](model-qa.md) for workflow-specific details.

## Response Behavior

- Content negotiation uses the `mediaType` parameter. JSON is the default; XML, text, and CSV are explicitly configured.
- File responses preserve generated filenames through the shared response helpers.
- Problem-style errors are returned by `GlobalExceptionHandler` with an `X-Error-Message` header where applicable.
- Domain exceptions are intended to map to 422, bad requests to 400, and no-content results to 204. Generic fallback status construction remains fragile and requires care when changing exception behavior.
- Read-only responses may include cache-context, `Cache-Control`, ETag, and `Last-Modified` headers when the response can be classified and revalidated.
