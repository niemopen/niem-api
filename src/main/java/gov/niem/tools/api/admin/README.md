
# Internal Type Edit Harness

This administrative harness is for controlled repair of persisted type records. It is not a controller, is not included in the OpenAPI contract, and is not an authentication mechanism. Access to the command and database credentials is the current operational authorization boundary.

## Request File

The request file may contain one JSON object or a top-level array. Each request identifies a type by steward, model, version, and QName. Every changed field must include its expected current value.

```json
{
  "stewardKey": "niem",
  "modelKey": "model",
  "versionNumber": "6.0",
  "typeQname": "nc:DateType",
  "expected": {
    "base": "xs:string"
  },
  "changes": {
    "base": null
  }
}
```

An explicit `null` clears a nullable field. An omitted field is not changed. The initial supported fields are `base`, `definition`, `category`, `derivation`, and `pattern`.

## Batch Requests

An array is previewed or applied in one batch. A dry run reviews every entry and prints a count followed by one summary line per error. The dry-run command exits unsuccessfully when errors exist. Apply mode uses one transaction for the complete array and stops on the first error, so an expected-value failure rolls back the entire batch.

```json
[
  {
    "stewardKey": "niem",
    "modelKey": "model",
    "versionNumber": "6.0",
    "typeQname": "nc:DateType",
    "expected": {
      "base": "xs:string"
    },
    "changes": {
      "base": null
    }
  },
  {
    "stewardKey": "niem",
    "modelKey": "model",
    "versionNumber": "6.0",
    "typeQname": "nc:AmountType",
    "expected": {
      "base": "xs:decimal"
    },
    "changes": {
      "base": null
    }
  }
]
```

## Execution

The command defaults to dry-run mode. It requires an explicit profile and matching target confirmation. Database values continue to come from the normal `POSTGRES_URL`, `POSTGRES_USER`, and `POSTGRES_PASSWORD` environment variables.

```text
gradlew.bat typeEdit -PtypeEditRequest=repair.json -PtypeEditProfile=dev -PtypeEditConfirm=dev
gradlew.bat typeEdit -PtypeEditRequest=repair.json -PtypeEditProfile=dev -PtypeEditConfirm=dev -PtypeEditApply=true
```

Use `staging` or `prod` only after confirming the connection target and taking the required backup or snapshot. Apply mode rechecks expected values while holding a row lock and records the change through the existing persistence and audit path.

## Type History Service

`TypeHistoryService` provides internal Envers-backed queries without a controller. `history(TypeHistoryRequest)` returns every recorded revision for one currently persisted type, including the revision number, timestamp, revision type, base reference, category, derivation, pattern, definition, and audit user fields. `historyAll(List<TypeHistoryRequest>)` returns the same result grouped by target.

The service reads the Envers audit projections read-only and does not modify audit tables. It preserves historical base IDs even when an old audit row points to a related type that has since been removed. The current default Envers revision metadata contains the revision number and timestamp. The application auditor currently records `default`, so authenticated operator and change-set metadata remain future model-management work.

Run the history harness with a single history request or the existing type repair batch file. The repair file's `expected` and `changes` properties are ignored for history queries:

```bash
./gradlew.bat typeHistory -PtypeHistoryRequest=hold/type-base-repairs.json -PtypeHistoryProfile=prod
```

The result contains one history list per requested type, including revision number, timestamp, revision type, previous/current base references, and audited type fields. This command is read-only and does not require the API web server.
