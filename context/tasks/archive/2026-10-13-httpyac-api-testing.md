
# httpYac API Testing And Deployment Checks

Status: Confirmed
Date: 2026-10-13

Continued: 2026-10-17
Confirmed: 2026-10-20

This task records the proposed local and GitLab API testing workflow using the existing committed `.http` request files, httpYac parameterized execution, response assertions, golden files, and post-deployment checks.

## Completed Work

- [x] Confirmed that httpYac is a local, MIT-licensed alternative that supports `.http` and `.rest` files, CLI execution, VS Code integration, assertions, scripts, environments, and JUnit output.
- [x] Confirmed that the existing request files use constructs supported by httpYac, including `{{variable}}` substitutions, `@variable = value` definitions, multipart bodies, and `< file` body imports.
- [x] Confirmed that httpYac can execute all requests in one file with `--all` and can execute multiple files through a glob pattern.
- [x] Confirmed that request regions and `@loop` can replace repeated manual commenting and uncommenting of parameter values.
- [x] Confirmed that simple assertions can check status, headers, body fields, response duration, and related response properties.
- [x] Confirmed that post-response JavaScript can perform complex assertions and compare response content with committed golden files.
- [x] Confirmed that httpYac exposes parsed response bodies, text bodies, and raw binary bodies for script-based comparisons.
- [x] Confirmed that httpYac can emit JUnit XML suitable for GitLab test reports.
- [x] Documented a staged deployment strategy that runs broad tests against staging and a smaller deterministic smoke suite against production.

## Current Repository Context

- The committed manual request files are under `src/test/resources/api_requests/` and cover application metadata, data browsing, search, transformations, migration, and validation.
- The current files are written for the VS Code REST Client extension and use environment values from `.vscode/settings.json`.
- The current environment values include local, production, and MEP base URLs, a multipart boundary, and transformation format values.
- The existing request files contain both successful and intentionally failing cases. A request should have an explicit assertion when its expected status or output is part of a test contract.
- Relative fixture paths and golden files should remain repository-relative so other developers and CI runners do not need machine-specific paths.
- httpYac may not automatically consume the existing `rest-client.environmentVariables` settings. Shared non-secret values should be moved to httpYac-compatible `.env` files, an `httpyac.config.js` file, or command-line variables.

## Parameterized Requests

Use a loop when the same request should run with several values:

```http
{{
  exports.mediaTypes = ["json", "csv"];
}}

###
# @loop for mediaType of mediaTypes
# @name messageSpecification
POST {{baseUrl}}/validation/message-specification?mediaType={{mediaType}}
Content-Type: multipart/form-data; boundary={{boundary}}

--{{boundary}}
Content-Disposition: form-data; name="file"; filename="{{pass_filename}}"
Content-Type: application/zip

< {{pass_file}}
--{{boundary}}--
```

The request runs once for each value. Loop-generated request names receive an index so the executions can be distinguished in output and reports.

Use separate regions when cases have substantially different request bodies, fixtures, or expected results:

```http
### JSON response
@mediaType = json
POST {{baseUrl}}/some-endpoint?mediaType={{mediaType}}

?? status == 200

### CSV response
@mediaType = csv
POST {{baseUrl}}/some-endpoint?mediaType={{mediaType}}

?? status == 200
```

Avoid relying on multiple definitions of the same variable in one request region. Use a loop or separate regions so the selected value is unambiguous and each execution has a distinct report entry.

## Response Assertions

Without explicit assertions, a run primarily confirms that the request could be executed. Add `??` assertions for simple contracts:

```http
?? status == 200
?? header content-type includes application/json
?? body valid exists
?? duration < 2000
```

Use a post-response JavaScript block for conditional logic or nested output checks:

```http
{{
  const assert = require("assert");

  test("returns a valid report", () => {
    assert.equal(response.statusCode, 200);
    assert.equal(response.parsedBody.valid, true);
    assert.ok(response.parsedBody.tests.length > 0);
  });
}}
```

Use `response.parsedBody` for JSON, `response.body` for text-oriented responses, and `response.rawBody` for binary responses. A thrown assertion failure causes the request test to fail and is included in JUnit output.

## Golden Files

Golden files should be committed beside the relevant request fixtures or under a clearly named expected-output directory. Keep their paths relative to the `.http` file.

### JSON Golden Files

Parse both values before comparing them so formatting and property ordering do not cause false failures:

```http
@golden = ../../golden/version.json

GET {{baseUrl}}/version
?? status == 200

{{
  const assert = require("assert");
  const fs = require("fs");
  const path = require("path");

  const expected = JSON.parse(
    fs.readFileSync(path.resolve(__dirname, golden), "utf8")
  );

  test("matches the version golden file", () => {
    assert.deepStrictEqual(response.parsedBody, expected);
  });
}}
```

### XML, CSV, And Text Golden Files

Normalize line endings and other known formatting differences before comparing text:

```http
@golden = ../../golden/output.xml

GET {{baseUrl}}/some-endpoint
?? status == 200

{{
  const assert = require("assert");
  const fs = require("fs");
  const path = require("path");

  const normalize = value => value.replace(/\r\n/g, "\n").trimEnd();
  const expected = fs.readFileSync(path.resolve(__dirname, golden), "utf8");

  test("matches the XML golden file", () => {
    assert.strictEqual(normalize(String(response.body)), normalize(expected));
  });
}}
```

### Binary Golden Files

Deterministic binary responses can be compared as buffers:

```http
@golden = ../../golden/output.bin

GET {{baseUrl}}/some-binary-endpoint
?? status == 200

{{
  const assert = require("assert");
  const fs = require("fs");
  const path = require("path");

  const expected = fs.readFileSync(path.resolve(__dirname, golden));

  test("matches the binary golden file", () => {
    assert.deepStrictEqual(response.rawBody, expected);
  });
}}
```

Exact binary comparisons may be inappropriate for ZIP files if archive timestamps, entry order, or other metadata vary. Prefer comparing extracted entries or a stable digest when the archive format is not deterministic. Golden output should also normalize or remove timestamps, generated IDs, absolute paths, and other intentional variability.

## Local Execution And JUnit Output

The CLI can execute the committed request files and write JUnit XML. The exact variable set must be supplied through an environment file, `httpyac.config.js`, or command-line variables:

```powershell
npm run http:test:junit -- --env localhost
```

The full suite should not be treated as passing merely because requests returned a response. Expected statuses and output contracts should be expressed through assertions so the JUnit report reflects meaningful behavior.

The httpYac version should be pinned through a project dependency and lockfile, or through a pinned container image, rather than resolving an unbounded latest version during CI.

## GitLab Staging And Production Testing

Staging and production should both be tested. A staging pass is not proof that production will behave identically because the environments can differ in application profiles, packaged dependencies, CMFTool resources, database contents, indexes, reverse proxies, resource limits, and network behavior.

The preferred deployment flow is:

```text
Build one immutable artifact
  -> deploy that exact artifact to staging
  -> run the broad API suite
  -> deploy that exact artifact to production
  -> run a deterministic production smoke suite
```

### Staging

Run the broad suite against staging, including:

- Transformation and validation fixtures.
- Expected successful and failing requests.
- Golden-file comparisons.
- Large or expensive cases when the environment can support them.
- Regression cases for previously observed deployment-only failures.

### Production

Run a small smoke suite after each production deployment. It should use safe, deterministic, non-sensitive fixtures and include the known CMF-to-XSD regression case. A transformation request is appropriate when it is stateless and resource-bounded, but the full transformation and validation suite should not run against production on every deployment.

Use GitLab CI variables for the deployed base URL and any secrets. Do not commit production credentials or machine-specific paths. The current application configuration can log request payloads, so production checks must use non-sensitive fixtures and should be reviewed alongside production logging policy.

### GitLab Job Shape

The deployment-check job should wait for the deployed service, run httpYac, preserve the report on failure, and publish it as a GitLab JUnit report:

```yaml
api-post-deploy-check:
  stage: post-deploy
  needs:
    - deploy-staging
  image: node:22

  script:
    - npm ci
    - mkdir -p build
    - |
      httpyac send "src/test/resources/api_requests/smoke/**/*.http" \
        --all \
        --quiet \
        --junit \
        --var "baseUrl=${DEPLOY_URL}/v2" \
        > build/api-tests.xml

  artifacts:
    when: always
    reports:
      junit: build/api-tests.xml
    paths:
      - build/api-tests.xml
```

The actual job should use the repository's existing deployment job names, stages, runner images, and environment variables. The staging job should use the broad test glob, while the production job should use the production smoke glob. GitLab will display passed and failed cases in pipeline and merge-request test-report views and retain the raw XML as an artifact.

## Next Implementation Plan

- [x] **Audit decision**: Keep httpYac `6.16.7` pinned for the initial evaluation. Do not apply `npm audit fix --force`, because npm proposes the breaking downgrade to httpYac `2.4.0` and the underlying `braces` advisory has no patched release.
- [x] **Local verification**: Start the local API and run the smoke suite against the `localhost` environment.
- [x] **Transformation regression**: Add the CMF-to-XSD transformation to the smoke suite with explicit status, content-type, and output assertions, including the previously observed deployment-only failure case.
- [ ] **Production redeployment verification**: Deploy the updated CMF Tool library that fixes the missing packaged resource, then rerun the production smoke suite and confirm CMF-to-XSD succeeds.
- [x] **Parameterized requests**: Convert a validation request to run multiple media types with `@loop`, and assert the expected response format for each execution.
- [x] **Golden files**: Add deterministic JSON, CMF, or XSD golden-file comparisons first. Handle ZIP outputs with entry-wise comparisons or stable digests rather than raw archive comparisons when metadata varies.
- [x] **Suite organization**: Exclude template requests from the full command and keep the full collection separate from dedicated smoke and output-mode-specific commands.
- [x] **Negative assertions**: Add an application-level invalid-CMF report test with expected status and response assertions.
- [x] **Malformed request assertions**: Add a stable response-reporting workaround for the missing-file multipart case and structured assertions for stable unsupported-input responses.
- [x] **GitLab integration**: Add staging and production httpYac jobs that install the pinned dependency, run curated acceptance checks, and publish JUnit XML with `when: always`.

## npm Audit Review

- The current dependency tree is `httpyac@6.16.7 -> globby@14.1.0 -> fast-glob@3.3.3 -> micromatch@4.0.8 -> braces@3.0.3`.
- GitHub advisory `GHSA-vfj7-8cjw-p6xm` / `CVE-2026-93687` reports a high-severity stack-exhaustion denial of service in deeply nested brace patterns.
- The advisory affects all `braces` versions through `3.0.3`, which is currently the latest npm release, and lists no patched version.
- The `braces` package has not received a release addressing this issue; its security issue remains open with no assignee or fix pull request, and the maintainer has disputed the report. There is no reliable upstream fix date.
- httpYac is not dormant: its repository has recent commits and ongoing issue/PR activity. Maintenance is intermittent, however; the latest published npm version remains `6.16.7` from 2025-03-30, the latest repository commit observed was 2026-03-04, and its current dependency tree still uses `globby`.
- npm reports five high-severity packages, but they are one transitive vulnerability propagated through `micromatch`, `fast-glob`, `globby`, and httpYac rather than five independent root causes.
- npm's automatic remediation is to install httpYac `2.4.0`, a breaking downgrade that predates the selected current CLI feature set. It was not applied.
- The vulnerable code is used for CLI glob expansion. The current repository passes static, committed request globs rather than attacker-controlled patterns, which reduces exposure but does not eliminate the dependency finding.
- httpYac request scripts can execute Node.js code and access local files. CI must therefore run only trusted request files in an isolated job with no unnecessary credentials or privileged host access.
- Keep the audit finding visible, monitor for a patched `braces` or httpYac dependency release, and reassess before making httpYac a blocking CI dependency. Do not add an audit suppression without an approved security decision.

## Validation And Known Limits

- [x] The tool capabilities and proposed workflows were checked against the current httpYac documentation and source interfaces.
- [x] The examples use repository-relative paths and avoid machine-specific absolute paths.
- [x] Installed httpYac `6.16.7` as a pinned local development dependency with npm lockfile support.
- [x] Added committed non-secret httpYac environments for the default local API, production, and MEP endpoints.
- [x] Added an initial smoke suite for application metadata with six status and content-type assertions.
- [x] Ran the initial smoke suite against the public production API; three requests and six assertions passed.
- [x] Generated and inspected a valid JUnit report containing the six smoke assertions.
- [x] Ran the smoke suite against the local API; three requests and six assertions passed.
- [x] The local API reports CMFTool `1.1.0` and CMF `1.0.0`. The earlier production smoke check reported CMFTool `1.0` and CMF `1.0`, confirming deployment-relevant version drift.
- [x] Added an assertion-backed CMF-to-XSD smoke request that checks status, ZIP content type, download filename, and ZIP signature bytes.
- [x] Added semantic CMF-to-XSD ZIP comparison that ignores archive metadata and compares entry names and decompressed contents.
- [x] Ran the expanded local smoke suite; four requests and ten assertions passed.
- [x] Reran the expanded local smoke suite after the updated CMF Tool library changes; four requests and ten assertions passed.
- [x] Added a parameterized CMF validation request for JSON and CSV response formats using the shared `mediaTypes` environment array and `@loop`.
- [x] Added an assertion-backed invalid-CMF validation report request for application-level negative behavior.
- [x] Ran both parameterized validation requests against the public production API; JSON and CSV status, format, and output assertions passed.
- [x] Reran the local parameterized validation request after restarting the API; JSON and CSV executions passed with status, format, and output assertions.
- [x] Direct httpYac JUnit output omits CSV attachment assertions; `run-validation-formats.cjs` now validates the CSV response contract and emits the missing JUnit test cases.
- [x] Added an XSD-to-XSD golden-file smoke request comparing normalized output with `src/test/resources/transform/niem-core-5.0.output.xsd`.
- [x] Ran the XSD golden-file smoke request locally; status, response-header, and golden-file assertions passed and were included in JUnit output.
- [x] Updated the full request command to exclude dedicated smoke files and template files while retaining the existing exploratory and negative request files.
- [x] Added `context/TESTING.md` as the canonical matrix for Java tests, HTTP request checks, smoke tests, reporting behavior, and outstanding coverage gaps.
- [x] Added the application-level invalid-CMF negative smoke request and verified its JUnit report against the public API.
- [x] Added shared validation-report assertions for stable JSON validation fixtures, including passed and failed report outcomes.
- [x] Added CMF JSON/CSV response assertions for successful and application-level failed reports, plus structured assertions for unsupported versions and invalid extensions.
- [x] Added structured `400 application/problem+json` assertions for invalid transform input, missing transform parameters, and unsupported migration input.
- [x] Made unsupported-CMF assertions accept both `1.0` and `1.0.0` detail text emitted by different API deployments.
- [x] Added environment-specific CMF, CMFTool, and CMF-to-XSD expectations, including the current production known-failure state and the future `pass` switch.
- [x] Updated production CI checks to select the `prod` httpYac environment and added required environment-scoped staging expectation variables.
- [x] Added a stable missing-file invariant that rejects an apparent proxy `200` unless the response explicitly identifies the proxy rejection page.
- [x] Restored parameterized upload and source filename variables in the assertion-backed fixtures, using separate values where the upload filename intentionally differs from the source artifact.
- [x] Added a curated `http:test:assertions` command for the stable assertion-backed request set.
- [x] Updated all JUnit npm scripts to persist reports under predictable `build/reports/http/*.xml` paths through cross-platform Node wrappers.
- [x] Moved existing httpYac XML artifacts from `build/` into `build/reports/http/` and updated CI artifact paths.
- [x] Added a Gradle `httpJunitHtml` task with isolated Ant/Xalan report-tool dependencies for local HTML viewing.
- [x] Added Gradle verification tasks that delegate to the pinned httpYac npm scripts, including curated, full, smoke, golden, negative, and JUnit runs.
- [x] Added the repository-local CSV JUnit adapter and verified a six-test JUnit report against the public API.
- [x] Ran the curated assertion-backed request command against the public production API; 22 requests completed successfully.
- [x] Ran environment-specific smoke checks against local and production; both completed four requests successfully, with production treating the known CMF-to-XSD resource failure as the expected current result.
- [x] Verified persisted JUnit output for the assertion suite (`64` tests, `0` failures) and the validation-format adapter (`6` tests, `0` failures).
- [x] Ran the complete local httpYac JUnit collection through Gradle; `87` tests completed with `0` errors and `0` failures.
- [x] Added the semantic ZIP comparator and verified it against the existing generated CMF-to-XSD ZIP output and golden ZIP.
- [x] Ran the expanded production smoke suite; the CMF-to-XSD request reproduced HTTP 500 with `Cannot invoke "java.io.File.toURI()" because "sdF" is null`, while the three metadata requests passed.
- [x] Ran the existing CMF-to-CMF multipart transformation request through httpYac against the public production API; one request succeeded.
- [x] Duplicated the current non-secret REST Client environment values into `.httpyac.json`; the existing VS Code settings remain unchanged for compatibility.
- [ ] The current request files do not yet form a complete assertion-backed smoke suite.
- [ ] The full request collection still contains exploratory requests without assertions and requests whose public responses are proxy-generated or currently return server errors.
- [x] Corrected the relative source paths for the assertion-backed negative fixtures; the curated suite no longer reports unresolved file imports.
- [x] Added the initial XSD golden-file comparison; additional output formats remain open.
- [x] Added `check-http-api-staging` and `check-http-api-production` GitLab jobs with curated acceptance checks, retained logs, and JUnit artifacts; deployment execution remains pending environment access and coordinated release timing.
- [ ] The correct deployment-stage names, runner image, Node/npm availability, and `DEPLOY_URL` variable must be confirmed before adding the CI job.
- [x] Reviewed the five high-severity transitive `braces` findings and confirmed that they represent one unpatched dependency vulnerability; the suggested automatic fix would downgrade httpYac to `2.4.0` and was not applied.
- [ ] npm installation reported that the `protobufjs` postinstall script was blocked by the local npm script policy; HTTP smoke testing did not require it.

## Recommended Follow-Up Work

- [x] Install a pinned httpYac version and verify the existing application metadata requests against a read-only endpoint.
- [x] Add httpYac environment configuration for local, staging, production, and MEP base URLs without storing secrets.
- [x] Create a small `api_requests/smoke/` suite for safe post-deployment checks.
- [x] Add explicit status and content-type assertions to the initial smoke requests.
- [x] Add explicit CMF-to-XSD status, response-header, and binary-output assertions to the smoke suite.
- [x] Add the parameterized JSON/CSV CMF validation request and its response assertions.
- [x] Record the provisional handling of the unpatched httpYac transitive dependency finding: retain `6.16.7`, do not suppress the finding, and keep CI non-blocking until formal review.
- [ ] **Resolve npm audit vulnerability**: Monitor for an upstream `braces` or httpYac fix; otherwise evaluate replacing the glob dependency, using a reviewed override or fork, or documenting a project-approved mitigation. Do not force-downgrade to httpYac `2.4.0` solely to satisfy npm audit.
- [ ] Deploy the updated CMF Tool library and rerun the production CMF-to-XSD smoke test.
- [ ] Verify the representative multipart request locally and against a controlled staging environment with explicit output assertions.
- [x] Resolve CSV attachment JUnit visibility with the repository-local validation-format report adapter.
- [x] Add the initial deterministic XSD golden-file assertion.
- [x] Add additional CMF golden-file assertion for deterministic CMF-to-CMF output; JSON, CSV, and other stable outputs remain open.
- [x] Add entry-wise semantic comparison for the CMF-to-XSD ZIP output; extend this to other archive formats as needed.
- [x] Add a staging GitLab job that runs the curated acceptance suite and publishes JUnit output.
- [x] Add a production GitLab job that runs only the safe smoke and golden suites and publishes JUnit output.
- [ ] Add readiness polling before each post-deployment check and fail with a clear diagnostic when the deployed service does not become ready.
- [ ] Review production request-payload logging before enabling multipart production checks.
- [ ] Confirm that staging and production deploy the same immutable application artifact or image digest.

## Acceptance Criteria

- [x] Developers can run the initial committed `.http` smoke requests through httpYac without an account or cloud storage.
- [x] One request can be executed for JSON and CSV parameter values in a single run, with separate executions.
- [x] Initial smoke assertions detect incorrect status codes and response headers.
- [x] Assertions cover response status, headers, JSON fields, CSV fields, and relevant CMF-to-XSD binary output content.
- [x] At least one text response is compared against a committed golden file.
- [ ] A staging pipeline runs the broad API suite and publishes a readable JUnit report.
- [ ] A production deployment pipeline runs the safe smoke suite, including the known transformation regression case, and publishes a readable JUnit report.
- [ ] Failed API checks fail the corresponding GitLab job while retaining the JUnit report and diagnostic artifacts.

## Closure

- [x] User reviewed the implementation and approved closure with the unresolved follow-up work deferred.
- [x] Deferred follow-ups remain documented in this record and the canonical testing/planning context rather than being marked complete.
- [x] No commit was created as part of task closure.
