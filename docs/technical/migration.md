
# Migration

## Route And Inputs

`POST /v2/migration/cmf` accepts a CMF multipart file with `from`, `to`, and optional `stewardKey` and `modelKey` fields. The default steward key is `niem` and the default model key is `model`.

The current workflow migrates stored CMF subsets between model versions. It requires a valid forward `Version.next` chain and supports migration to subsequent versions through multiple one-step passes.

## Migration Flow

`MigrationService` walks the stored `Version.next` chain one version at a time. Each pass handles object and data properties, class types, datatypes, facets, subproperties, and augmentation records.

Dependencies such as namespaces, property groups, types, and base types are added to the output model as needed. Cardinalities are adjusted when the target model makes the old minimum or maximum invalid.

The service records missing components, missing migration links, successful mappings, renamed or moved items, and dependencies in a migration report. The response is a ZIP containing migrated CMF plus JSON and CSV reports.

## Version Relationships

The entity hierarchy preserves `prev` and `next` links for version migration history. Migration and lineage behavior must preserve those relationships and distinguish source-component reuse from newly created target content.

## Limitations

- A model that includes a NIEM or other supported subset plus extensions is not fully supported.
- Migration tests primarily verify that workflows complete; semantic assertions over all migrated CMF content and JSON/CSV reports remain incomplete.
- Missing migration links and components require manual resolution.
- A component may be unmigratable because no target counterpart exists or because the corresponding migration rule has not been added.

See [Testing](testing.md) for the reduced migration regression fixture and focused commands.
