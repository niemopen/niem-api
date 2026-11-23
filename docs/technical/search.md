
# Search

## Routes

- `GET /v2/search/properties` searches property entities.
- `GET /v2/search/properties/formats/cmf` returns matching properties as CMF JSON or XML.
- `GET /v2/search/types` searches type entities.
- `GET /v2/search/types/formats/cmf` returns matching types as CMF JSON or XML.
- Hidden `GET /v2/search/index` triggers a mass index rebuild.

## Indexing

`SearchService.runIndexer()` listens for `ApplicationReadyEvent` and indexes `Steward`, `Model`, `Property`, and `Type` into the local Lucene directory. The separate index-build listener for `Version`, `Namespace`, `Subproperty`, and `Facet` is disabled because those entities have known indexing errors.

Startup indexing is controlled by `app.search.index-on-startup`. Development and test profiles disable automatic indexing to avoid sharing a Lucene index between application contexts. Staging, production, and MEP enable it. The search controller can trigger an explicit rebuild when required.

## Analyzers And Filters

The custom Lucene analyzers include:

- `camel` for camel-case tokenization, HTML stripping, lowercasing, stemming, and ASCII folding.
- `nGram` for substring matching with 3-10 character n-grams.
- `case` for lowercase and ASCII-folding normalization used for sorting.

Property search supports NIEM version, token, substring, prefix, type, abstract/element, namespace category, sort order, and page filters. Type search supports NIEM version, token, substring, prefix, category, namespace category, sort order, and page filters.

### Property Search Filters

| Filter | Description |
| --- | --- |
| NIEM version number | Search across all models based on a specific version of NIEM to find interoperable results. |
| token | Search for full tokens in component names and definitions with stemming. For example, `arm` returns `Arm`, `Armed`, and `Arming`, but not `Alarm`, `Firearm`, or `Harm`. |
| substring | Search for partial text in component names and definitions. For example, `arm` returns `Arm`, `Armed`, `Arming`, `Alarm`, `Firearm`, and `Harm`. |
| prefix | Filter results on the given prefix or prefixes. |
| type | Filter results by substring matching on one of the given types. For example, `text` and `boolean` match properties whose types include `nc:TextType` and `niem-xs:boolean`. |
| isAbstract | Return abstract or concrete properties. |
| isElement | Return elements or attributes. |

Search is limited to 100 results, defaults to the current NIEM version and `rank_qname` ordering, returns `204 No Content` for no hits, emits `X-Total-Count`, and provides page-navigation headers. JSON search responses use the stable `PagedModel` envelope; CMF search responses retain their CMF body and use the same ordering and pagination headers.

## Current Limitations

- Steward and model search filters are accepted in some service signatures but are not wired into the controller and query path.
- HTTP response, CMF output, index-update, and staging/production comparison coverage remains incomplete.
- Index rebuild setup must not run automatically against production.
- Clients should send an explicit `sortOrder` when they need an ordering other than `rank_qname`.
