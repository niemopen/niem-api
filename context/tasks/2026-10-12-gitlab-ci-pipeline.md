
# GitLab CI/CD Pipeline Hardening

Status: Ready for review
Date: 2026-10-12

This task records the GitLab CI/CD review, test-stage implementation, Java 25 container integration, deployment safety improvements, and follow-up recommendations.

## Completed Work

- [x] Reviewed the existing GitLab stages, branch rules, deployment jobs, Artifactory usage, and shell-runner assumptions.
- [x] Made application tests and Checkstyle blocking automatic test-stage jobs.
- [x] Added `SKIP_TESTS=true` support to skip the test and Checkstyle jobs when explicitly requested.
- [x] Configured JUnit and Checkstyle report artifacts to remain available after failed jobs.
- [x] Ran both `checkstyleMain` and `checkstyleTest` in CI.
- [x] Enabled recursive Git submodule checkout through `GIT_SUBMODULE_STRATEGY`.
- [x] Disabled scheduled pipelines and removed the obsolete scheduled restart job.
- [x] Standardized branch rules to use one branch condition per rule.
- [x] Restricted publishing, deployment, restart, logging, and status controls to deployment branches.
- [x] Kept `dev` limited to application JAR build, tests, Checkstyle, and container-build verification without publishing or deploying.
- [x] Renamed jobs to action-oriented names, including `build-app-jar`, `check-app-tests`, `check-code-quality`, `build-and-publish-image`, `check-container-build`, `restart-app`, `view-app-logs`, and `deployment-status`.
- [x] Preserved separate Artifactory credentials for the GTRI-wide Java base-image registry and the project image registry.
- [x] Replaced password command-line arguments with `--password-stdin` Podman logins.
- [x] Added the `JDK_REPO_IMAGE` build-image variable and passed the selected base image through the `JAVA_BASE_IMAGE` Docker build argument.
- [x] Added a Docker health check using the `HEALTHCHECK_URL` environment variable.
- [x] Added a shared `.container-build-template` for base-image pull, container build, and cleanup behavior.
- [x] Kept image build and publish in one job while allowing `dev` to build without pushing.
- [x] Added remote dangling-image pruning after deployment and local image cleanup after container builds.
- [x] Made removal of an absent container non-failing.
- [x] Added `.deploy-template` to share normal and local-image deployment behavior.
- [x] Added branch-scoped deployment `resource_group` locks to deployment, restart, and smoke-test jobs.
- [x] Changed deployment to use candidate containers and retain the previous container until the candidate is healthy.
- [x] Added rollback behavior for candidate startup, health, and container-promotion failures.
- [x] Added post-deployment checks for Actuator health, `/version`, and `/stewards/count`.
- [x] Made application-log and deployment-status jobs manual, optional, and independent so operators can inspect the deployment before or after a restart or failed deployment.
- [x] Added VS Code YAML support for GitLab's `!reference` tag through `yaml.customTags`.
- [x] Added GitLab's stable SAST, secret detection, SBOM-based dependency scanning, container scanning, and browser DAST templates to the custom pipeline instead of enabling the full Auto DevOps pipeline.
- [x] Scheduled post-deployment smoke testing before parallel container scanning and DAST, with container scanning configured to scan the external Artifactory image and report licenses.
- [x] Restricted DAST to staging pipelines and required the environment-scoped `DAST_TARGET_URL` variable; production is excluded.

## Current Behavior

- [x] `dev` builds the application JAR and runs tests and Checkstyle unless `SKIP_TESTS=true`.
- [x] `dev` builds the container image against the configured Java base image but does not push or deploy it.
- [x] `staging`, `prod`, and `mep` build and publish the container image, then deploy it.
- [x] Deployment pulls the new image before stopping the existing container.
- [x] Deployment waits up to two minutes for the candidate container health check.
- [x] A failed pull leaves the existing running container untouched.
- [x] A failed candidate deployment attempts to restart the previous container.
- [x] Dangling images are pruned after deployment without broadly pruning unrelated stopped containers.

## Validation And Known Limits

- [x] GitLab pipeline validation accepted the `!reference` syntax.
- [x] `git diff --check` passed for the CI and Dockerfile changes.
- [x] The configured Checkstyle command passed locally.
- [x] The CI YAML structure was inspected with a YAML parser; GitLab-specific `!reference` tags require GitLab-aware validation.
- [ ] The actual Podman build and remote deployment have not been run from this workstation because Podman is unavailable locally.
- [ ] Security template jobs require Linux/amd64 Docker or Kubernetes runners; the existing application jobs use shell runners, so runner assignment must be verified in GitLab.
- [ ] The SBOM dependency template requires a GitLab version supporting `Dependency-Scanning.v2` and synchronized package metadata for self-managed instances.
- [x] Disabled the SBOM template's automatic Gradle resolution job for the shell-runner pipeline and enabled manifest fallback; the resolution service cannot start on the current shell executor.
- [ ] `semgrep-sast` confirmed the runner mismatch: the shell executor ignored the template image and failed because `/analyzer` was unavailable; all included security jobs must be assigned to the Docker/Kubernetes security runner.
- [x] Corrected the Docker health-check command after the first dev container build showed that the runner's Podman version does not accept Docker's `CMD-SHELL` health-check type.
- [x] Confirmed that the `dev` container-build job succeeds with the Artifactory Java 25 base image and the Podman-compatible health check.
- [x] Diagnosed the first staging candidate startup failure as a TCP connection timeout from the staging container.
- [x] Removed deployment pre-script commands that deleted the existing container before the candidate rollback flow could inspect and retain it.
- [x] Confirmed the Hibernate ORM/Envers `7.1.6.Final` compatibility pin resolves the earlier `PostInsertEvent.getSession()` failures; a forced fresh `cleanTest test` run passed.
- [ ] The health check has not yet been verified against the final Artifactory base image.

## Recommended Follow-Up Work

- [x] Confirmed the Hibernate and Envers compatibility pin before relying on the blocking test stage for release confidence.
- [ ] Verify that the selected base image contains `wget`; update the Dockerfile health check if the image changes to a UBI variant without `wget`.
- [x] Run a `dev` pipeline with Java 25 installed on the shell runner and verify the GTRI Artifactory pull, container build, and cleanup.
- [ ] Run a staging deployment and verify the environment-scoped `HEALTHCHECK_URL` value for every profile.
- [ ] Exercise rollback safely in staging for failed image pull, failed startup, unhealthy application, and failed promotion scenarios.
- [x] Use GitLab's pinned container-scanning analyzer, which uses Trivy and produces the vulnerability report and CycloneDX SBOM.
- [x] Configure the SBOM-based dependency scanning template for Gradle manifests and dev dependencies at unlimited repository depth; full transitive graph resolution remains a Docker/Kubernetes-runner follow-up.
- [ ] Assign the security jobs to approved Docker/Kubernetes runners and verify access to GitLab analyzer images and the Artifactory registry.
- [ ] Obtain the exact GitLab runner tag for the Docker/Kubernetes security runner, then apply it consistently to `semgrep-sast`, `secret_detection`, `dependency-scanning`, `container_scanning`, and `dast` jobs.
- [ ] If full Gradle dependency-graph resolution is required, provide an approved Java 25/Gradle 9 resolution image and Docker/Kubernetes runner; the current pipeline intentionally uses manifest fallback instead.
- [ ] Run the first scans and review vulnerability, license, and SBOM findings before making security jobs blocking.
- [ ] Define the severity threshold, unfixed-vulnerability policy, and time-limited exception process before making the scan blocking.
- [ ] Publish immutable commit-based image tags and deploy by commit tag or digest rather than relying only on mutable branch tags.
- [ ] Add a preflight job that verifies Java 25, required CI variables, submodule availability, Podman access, and database configuration without printing secrets.
- [ ] Add Gradle dependency caching for shell runners where workspace persistence cannot be relied on.
- [ ] Add JaCoCo coverage reporting after the existing test failures are resolved.
- [ ] Add a narrowly scoped cleanup operation for stale candidate and previous containers left by interrupted jobs.

## Recommended Next Steps

- [ ] Install and verify Java 25 on every shell runner used by `build-app-jar`, `check-app-tests`, and `check-code-quality`.
- [ ] Confirm the GitLab environment-scoped values for `HEALTHCHECK_URL`, database variables, `JDK_REPO_IMAGE`, and both Artifactory instances.
- [ ] Push the `dev` branch and verify the complete build, test, Checkstyle, and container-build path.
- [x] Resolved the previously observed Gradle test failures through the Hibernate compatibility pin; the blocking test stage can now exercise the current suite.
- [ ] Run the first staging deployment with the candidate and rollback flow enabled.
- [ ] Review staging logs, container status, image pruning, and smoke-test results through the manual admin jobs.
- [ ] Complete the first security-enabled staging pipeline, review all scanner artifacts, and then set the vulnerability thresholds and exception policy.
