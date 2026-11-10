
# Model QA

Status: Read-only initial capability

Last reviewed: 2026-11-10

The API provides scoped, read-only quality-assurance checks for persisted NIEM model data. QA reports identify model issues without modifying database content.

## Routes

- `GET /v2/qa/rules` lists the available QA rules and their metadata.
- `POST /v2/qa/runs` executes selected rules for a requested scope and returns JSON by default.
- Add `?mediaType=csv` to return a CSV report.

## Supported Scopes

The initial implementation accepts these scope kinds:

- `database`: all applicable persisted model data.
- `model`: one steward/model.
- `version`: one model version.
- `namespace`: one namespace within a version.
- `entity`: one model entity.
- `field`: one field on an entity.

Scopes identify the steward, model, version, namespace, entity, and field as applicable. The current persisted-data adapter accepts database content only; draft, staged, CMF, and XSD inputs are not supported.

## Initial Rule

`TYPE.BASE.COMPLEX_OBJECT` identifies a `complex_object` type whose base type is a `complex_value` rather than another object type. The result includes the rule ID, scope, entity, field where applicable, problem value, and diagnostic comment.

The rule is diagnostic only. It does not repair model data, apply changes, or expose a mutation route.

## Example

```json
{
  "scope": {
    "kind": "version",
    "stewardKey": "niem",
    "modelKey": "model",
    "version": "5.0"
  },
  "ruleIds": ["TYPE.BASE.COMPLEX_OBJECT"]
}
```

Use the same request with `kind` set to `database`, `model`, `namespace`, `entity`, or `field` when the corresponding identifiers are supplied.

## Current Evidence

- Unit, database-integration, scope-matrix, and controller contract tests are active.
- JSON and CSV report behavior has explicit controller assertions.
- The initial rule was added as a diagnostic to resolve an issue discovered in the original database migration.

## Current Boundaries

- The current source adapter reads persisted database types only.
- Draft overlays, staged content, CMF files, XSD files, and change-request previews are not accepted.
- The rule catalog currently contains one type rule; property, namespace, facet, subproperty, NDR, and broader model-content checks are not available.
- Report findings expose the current rule result fields; consumers should not rely on diagnostic comments as a substitute for structured fields not present in the response.
- Authentication, authorization, resource limits, and audit-aware access policy are required before broad production exposure.
- QA execution is separate from mutation and does not provide a repair route.

## Verification

Focused QA tests run through the normal Java test and Checkstyle commands. Deployed HTTP coverage for the QA routes is not currently included.

Implementation and test sources are under `src/main/java/gov/niem/tools/api/qa/` and `src/test/java/gov/niem/tools/api/qa/`.
