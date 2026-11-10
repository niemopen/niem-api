
# Data Model

## Persistence Hierarchy

The database model is hierarchical:

- `Steward` owns ordered `Model` entities.
- `Model` belongs to one `Steward` and owns ordered `Version` entities.
- `Version` belongs to one `Model`, may reference a compatible NIEM `Version` through `niemVersion`, and owns `Namespace` entities.
- `Namespace` belongs to one `Version` and owns `Property` and `Type` entities.
- `Property` and `Type` inherit common identity, namespace, version, migration, and search behavior from `Component` and the base entity classes.
- `Property` can reference a `Type`, a substitution-group head `Property`, and contained `Subproperty` associations.
- `Type` can reference a base `Type`, contain data-property usages and `Subproperty` associations, and own `Facet` constraints.
- `Subproperty` joins a containing `Type` to a contained `Property` with cardinality, sequence, and definition data.
- `Facet` represents datatype constraints such as enumeration, pattern, length, numeric, and whitespace restrictions.

## Shared Entity Behavior

- `BaseEntity` supplies generated IDs, audit fields, JSON/XML identity metadata, route and title contracts, summaries, and parent-entity contracts.
- `BaseStewardEntity` and `BaseModelEntity` provide shared steward and model lookup behavior.
- `BaseVersionedEntity` supplies `prev` and `next` links used to map migration histories between releases.
- `BaseVersionEntity` supplies current-version lookup, source-component reuse, calculated lineage, deprecation state, version summaries, and NIEM-version lookup.
- `BaseNamespaceEntity` supplies namespace and version summaries for namespace-owned entities.
- `BaseCmfEntity` defines conversion to CMF and adding an entity to a CMF model.

Most database entities are Envers-audited. Database constraints and service-level checks enforce scoped uniqueness for models within stewards, versions within models, namespaces within versions, components within namespaces, and subproperties within type/property associations.

## Serialization And CMF

Entities expose JSON/XML-oriented route, identity, title, summary, and type metadata. CMF conversion is implemented on model-content entities but remains incomplete for some higher-level objects. In particular, `Version.toCmf()` currently creates an empty CMF model, and version/namespace CMF controller paths document incomplete content assembly.

The application uses `Type` broadly for both NDR classes and datatypes. It uses `Subproperty` for what newer NDR terminology calls a child property association.

## Write Boundary

The public data API is primarily read-only. Create, update, and delete mappings remain unimplemented for model content. Model-management writes are not exposed; any write capability would require explicit authentication, authorization, audit, validation, lifecycle, conflict, and protected-write decisions.
