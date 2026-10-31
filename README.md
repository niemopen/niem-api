
# NIEM API 2.0

This is a Java Spring Boot REST API and backend implementation for NIEM tool functionality.  It includes support for NIEM and NIEM-based community models, search, transformations, NIEM subset migrations, and validation.

## Purpose

Provide existing NIEM tool capabilities:

- as open source code for NIEMOpen
- for use with both NIEM reference and user data models
- via an API to make functionality easily accessible to other developers and to avoid tool lock-in
- without requiring users to install and run code locally on their own systems

Support future NIEM model management:

- Maintain and update the NIEM data model
- Build artifacts necessary for publishing NIEM model packages
- Support harmonization work in the NBAC
- Support rapid prototyping for model and NDR updates

Maintain legacy support for older NIEM versions

Support multiple serializations of NIEM

- Leverage CMF and CMF transformations as a modular approach to multi-format support
- Provide direct support for NIEM JSON

## Features

### Data model

The SSGT and other NIEM tools have provided support for a single data model - the NIEM reference data model.  This application provides multi-model NIEM support.  This will allow published message models from the community to be included in searches and subsets, and will give users access to the same functionality that will be used to support NIEM model management.

Most support for the data model is currently implemented.

- [x] Stewards
- [x] Models
- [x] Versions
- [x] Namespaces
- [x] Properties
- [x] Types
- [x] Subproperties
- [x] Facets

The following model features are not yet implemented:

- [ ] Type unions
- [ ] Namespace local terminology
- [ ] NIEM 1.0 - 2.1 reference properties
- [ ] NIEM 2.0 - 2.1 augmentations
- [ ] Special EXT namespace support, including
  - [ ] Facets on datatype classes (complex types with simple content)
  - [ ] Class restriction
  - [ ] choice blocks

The API currently only supports read access to NIEM data models.  The ability to create, update, and delete models and their contents will be added in the future:

- [x] Read model content
- [ ] Create new model content
- [ ] Update existing model content
- [ ] Delete model content

Read-only `GET` responses may include cache metadata headers without changing their response bodies:

- `X-NIEM-Cache-Context` identifies the content lifecycle as `published`, `draft`, `mixed`, or `unknown`. Until a separate staged lifecycle is modeled, staged content is treated as `draft` for caching purposes.
- `Cache-Control: no-cache` is returned when the response contains model content with a known lifecycle context, allowing storage with revalidation while lifecycle-specific freshness policies are still being defined.
- `ETag` is returned when a response body can be conditionally revalidated. Matching `If-None-Match` requests receive `304 Not Modified`.
- `Last-Modified` is returned when audited modification dates are available for the response content.

Clients must continue to support responses that omit any of these optional headers.

### Search

Search models stored in the application's database, which includes the NIEM reference model and may include published and contributed IEPDs.

- [x] Properties
- [x] Types
- [ ] Codes

Property search features include:

| Feature | Description |
| --- | --- |
| NIEM version number | Search across all models based on a specific version of NIEM to find interoperable results. |
| token | Search for full tokens in component names and definitions with stemming. <br/> Example: "arm" returns property names with "Arm", "Armed", and "Arming" but does not return "Alarm", "Firearm", "Harm", etc. |
| substring | Search for partial text in component names and definitions. <br/> Example: "arm" returns property names with "Arm", "Armed", "Arming", "Alarm", "Firearm", "Harm", etc. |
| prefix | Filter results on the given prefix(es) |
| type | Filter results by substring matching on one of the given types. <br/> Example: An array with "text", "boolean" values matches properties with types that include nc:TextType and niem-xs:boolean |
| isAbstract | Return abstract or concrete (non-abstract) properties |
| isElement | Return elements or attributes |

### Transformations

The application leverages the CMF tool to transform supported representations of NIEM models to available output formats.  Current support:

Inputs:

- [x] CMF 1.0.0
- [x] NIEM XML Schemas (XSD), beginning with NDR version 3.0
- [ ] SSGT wantlist (to support users migrating from the SSGT, especially for NIEM 1.0 - 2.1)

Outputs:

- [x] CMF
- [x] NIEM XML Schemas
- [x] NIEM JSON Schema
- [x] Draft OWL representation
- [ ] Lite UML representation, such as PlantUML class diagram
- [ ] CSVs
- [ ] Documentation spreadsheet
- [ ] Model stats
- [ ] Legacy NIEM XML schemas (NIEM 1.0 - 2.1)

### Migration

- [x] Migrates a NIEM subset represent in CMF from one version to any subsequent version (multi-step support).
- [x] Generates a migration report to track changes and issues.
- [ ] Migrate a model that includes a NIEM or other supported subset, plus extensions.

Note that if a component cannot be migrated, there are two possible reasons:

- The component does not have a counterpart in a later version.
- The component does have a counterpart, but the migration rule has not been added so there is no link between the two.

Migration issues will need to be resolved manually.

### Validation

- [x] **XML** - Validate a XML file against provided XML schemas.

- [x] **XSD** - Validate a set of XML Schemas.

- [x] **CMF** - Validate a CMF XML file (v1.0.0) against the CMF schemas.

- [x] **XML catalog** - Validate a XML catalog against the OASIS eXML catalog schema.

- [x] **IEPD or message catalog** - Validate a NIEM 3.0 MPD catalog or a NIEM 5.0 IEPD catalog XML file against their schemas.

- [x] **NDR conformance** - Validate NIEM XML schemas against NDR REF and EXT Schematron rules.

  > [!NOTE]
  > There are 5 NDR 3.0 rules that were set to always throw errors to encourage user evaluation.  These rules were subsequently changed to text rules in NDR 4.0, no longer throwing automatic errors.  These 3.0 rules have been disabled here for more consistent rule handling.
  >
  > - Rule 4-3: Schema is CTAS-conformant
  > - Rule 7-1: Document is an XML document
  > - Rule 7-2: Document uses XML namespaces properly
  > - Rule 7-3: Document is a schema document
  > - Rule 9-83: Target namespace is absolute URI

  **NDR 6.0 Status**

  > [!WARNING]
  > NDR 6.0 conformance validation currently uses an older set of draft rules based on the 5.0 rule set but updated to 6.0 namespaces and rule numbers.  Support for the latest 6.0 NDR PSD01 rules requires additional work and is still pending. See issue #74 for the issue status.

- [ ] **JSON** - Validate a JSON instance document against its provided JSON schema.

- [ ] **JSON schema** - Validate a JSON schema document against the JSON schema specification.

- [ ] **CMF QA** - Check a CMF model for general QA issues.

- [ ] **Property QA** - Check a property for NDR conformance issues.

- [ ] **Type QA** - Check a type for NDR conformance issues.

## Notes

### Model QA

The API exposes read-only QA checks for model content. The initial implementation evaluates persisted database content, while the same rule and report contracts are intended for staged models, draft versions, CMF, and XSD inputs. The rule catalog identifies stable rule IDs, applicable scopes, and fields. A QA run accepts a database, model, version, namespace, entity, or entity-field scope.

- `GET /v2/qa/rules` lists available QA rules.
- `POST /v2/qa/runs` runs selected rules and returns a JSON or CSV report.
- Omit `ruleIds` to run all rules applicable to the requested scope.
- The initial rule is `TYPE.BASE.COMPLEX_OBJECT`, which finds complex object types with complex value type bases.

QA execution is read-only. Model mutation, repair, authentication, authorization, and production resource controls remain separate work.

### Terminology

**Type**

This application uses `Type` to encompass what the NDR now refers to as classes and datatypes.

**Subproperty**

This application uses `Subproperty` (based on XML Schema terminology sub-elements and sub-attributes).  The NDR now refers to these as Child Property Associations.

## Developers

### Build

Build jars and run tests:

```sh
./gradlew build
```

Run the application:

```sh
./gradlew bootRun
```

### HTTP request checks

See the [testing matrix](context/TESTING.md) for the purpose and current status of Java tests, HTTP request checks, smoke tests, JUnit reporting, and known gaps.

The committed HTTP request files under `src/test/resources/api_requests/` can be run locally with httpYac. Install the pinned Node development dependency first:

```sh
npm install
```

Run the initial read-only smoke checks against the local API or a configured environment:

```sh
npm run http:test:smoke -- --env localhost
npm run http:test:smoke -- --env prod
```

Run the parameterized CMF validation format check. This command uses response output because CSV download responses need their bodies available to the httpYac assertions:

```sh
npm run http:test:validation-formats -- --env localhost
```

Run the assertion-backed validation and intentional-error request checks:

```sh
npm run http:test:assertions -- --env localhost
```

Generate a complete JUnit report for the JSON/CSV validation check, including CSV attachment assertions. The report is saved to `build/reports/http/http-validation-formats.xml`:

```sh
npm run http:test:validation-formats:junit -- --env localhost
```

Run the deterministic XSD golden-file check:

```sh
npm run http:test:golden -- --env localhost
```

Run the non-template request collection, excluding the dedicated smoke checks:

```sh
npm run http:test:full -- --env localhost
```

The full request collection still includes intentional negative cases, but those requests need explicit expected-result assertions before they should be treated as blocking tests.

Generate JUnit XML for a test-report viewer or CI artifact. The report is saved to `build/reports/http/http-tests.xml`:

```sh
npm run http:test:junit -- --env localhost
```

Convert the generated httpYac XML reports into a local HTML page:

```sh
./gradlew httpJunitHtml
```

Open `build/reports/http/html/junit-noframes.html` in a browser.

Run the curated httpYac tests through Gradle. The default environment is `localhost`; override it with `-PhttpEnv=prod`:

```sh
./gradlew httpTest -PhttpEnv=localhost
./gradlew httpTestJunit -PhttpEnv=localhost
```

Staging deployment checks require the non-secret GitLab variables `HTTP_EXPECTED_CMF_VERSION`, `HTTP_EXPECTED_CMFTOOL_VERSION`, and `HTTP_EXPECTED_CMF_TO_XSD`. The last value is either `pass` or `known-failure`.

The root `package.json` is the dedicated private Node package for the httpYac request tests; there is no separate package file under `src/test/resources/api_requests/`. The shared non-secret environments and deployment expectations are defined in `.httpyac.json`. Keep credentials in ignored environment files or CI variables. Requests without explicit httpYac assertions are execution checks; add status, header, body, or script assertions when the response itself is part of the test contract.

### Search index startup

Startup indexing is controlled by `app.search.index-on-startup`. Development and test profiles disable automatic indexing to avoid sharing a Lucene index between application contexts. Staging and production enable it. The search controller can still trigger `SearchService.runIndexer()` explicitly when a rebuild is required.

### Compare XSD transform output

`TransformTest` preserves generated XSD output under `build/transform-output`:

- `CrashDriver-5.0.actual.zip` contains the actual multi-file CMF-to-XSD output.
- `niem-core-5.0.actual.xsd` contains the actual single-XSD output.

Run the focused tests first:

```text
./gradlew :test --tests "gov.niem.tools.api.transform.TransformTest"
```

Unzip the expected and actual ZIP files into separate directories, then compare them with `git diff --no-index`. The expected ZIP is `src/test/resources/transform/CrashDriver-5.0.zip`; the single-file expected output is `src/test/resources/transform/niem-core-5.0.output.xsd`.

**Build a new version of the application:**

- [ ] Update the version number in field `project.ext.draft` of file `build.gradle`
- [ ] Run tests
- [ ] Run checkstyle
- [ ] Build JavaDocs
- *Note: Ignore JavaDoc warnings for `use of default constructor, which does not provide a comment` when the class itself is documented*
- [ ] Build OpenAPI JSON file
- [ ] Build the application
- [ ] Deploy the application
- [ ] Update the search index
- [ ] Test endpoints

### OpenAPI documentation

API documentation files:

- **OpenAPI JSON** available at https://api.niemopen.org/v2/api-docs or in the project repo under `/docs/openapi.json`.
- **Swagger HTML** available at https://api.niemopen.org/v2/swagger-ui/index.html.

Build documentation:

```sh
./gradlew generateOpenApiDocs
```

Known issues:

- [ ] JavaDoc definitions for overridden methods

  OpenAPI schema components are not picking up JavaDoc definitions for methods that are overridden, either in the parent or the child.  This is why definitions are being repeated in the `@Schema` annotations.

- [ ] Project properties not expanded during `generateOpenApiDocs` gradle task.

The OpenAPI task imports the root `.env` file using an absolute project path for its forked Spring Boot process. Credentials remain external to the generated documentation and source code.

- [x] Request body parameters.

  Uploaded files for transform, migration, and validation endpoints are represented as multipart request-body parts using `@RequestPart`. Operation controls such as `from`, `to`, `stewardKey`, `modelKey`, and `mediaType` remain URL query parameters using `@RequestParam`.

  Explicit OpenAPI metadata is used for uploaded files; scalar query parameter descriptions are sourced from method Javadocs where supported.

  This preserves enum conversion, examples, defaults, and existing client request shapes.

### Lombok

This project uses lombok to reduce boilerplate code.  See the **Install** section of their [website](https://projectlombok.org/) to add support for your IDE.

Note: When reviewing Javadoc warnings, correct the original `src` file, not the  generated one under `build/generated/sources/delombok`.

### Environment variables

The application imports an optional root `.env` file. The same variables may be supplied through the process environment, container environment, CI/CD variables, or Spring command-line properties. Never commit `.env` or database credentials.

Application configuration variables:

| Variable | Required | Default or scope | Description |
| --- | --- | --- | --- |
| `POSTGRES_URL` | Yes for database-backed profiles | None | PostgreSQL JDBC connection URL used by the profile datasource configuration. |
| `POSTGRES_USER` | Yes for database-backed profiles | None | PostgreSQL username. |
| `POSTGRES_PASSWORD` | Yes for database-backed profiles | None | PostgreSQL password. Keep this secret. |
| `APP_BASE_URL` | No; required for staging deployment | Profile-specific public API URL | Public API base used in absolute entity, relationship, pagination, and OpenAPI links. |
| `APP_CORS_ALLOWED_ORIGINS` | No; required for staging deployment | Profile-specific client origins | Comma-separated browser origins authorized for CORS, including third-party frontends. |
| `SPRING_PROFILES_ACTIVE` | No | `dev` | Selects the Spring profile, such as `dev`, `staging`, `prod`, `mep`, or the build-time `openapi` profile used to generate API documentation. |

The conventional `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD` properties may also be used to override the corresponding Spring datasource settings. Deployment jobs use these names when starting the container.

Profile defaults for `APP_BASE_URL` are:

| Profile | Default API base URL |
| --- | --- |
| `dev` and `openapi` | `http://localhost:8080/v2` |
| `prod` | `https://api.niemopen.org/v2` |
| `mep` | `https://api.niemopen.org/mep` |

For example, a local installation can override the public API base at runtime with:

```bash
java -jar api-2.0.jar --app.baseUrl=http://localhost:9090/v2
```

Spring command-line properties take precedence over environment variables and profile configuration. The `APP_BASE_URL` environment variable is the normal choice for container and deployment configuration.

Deployment and CI variables:

| Variable | Required | Scope | Description |
| --- | --- | --- | --- |
| `HEALTHCHECK_URL` | Yes for deployment smoke tests | Container/deployment | Actuator health URL used by the container and deployment checks. Docker has a local default, but deployed environments should set it explicitly. |
| `POSTGRES_DIAGNOSTIC_HOST` | Yes for the manual staging database diagnostic | CI staging administration | PostgreSQL hostname used only for the network reachability probe. |
| `HTTP_EXPECTED_CMF_VERSION` | Yes for staging HTTP checks | CI staging checks | Expected CMF version. |
| `HTTP_EXPECTED_CMFTOOL_VERSION` | Yes for staging HTTP checks | CI staging checks | Expected CMFTool version. |
| `HTTP_EXPECTED_CMF_TO_XSD` | Yes for staging HTTP checks | CI staging checks | Expected CMF-to-XSD result, either `pass` or `known-failure`. |
| `DAST_TARGET_URL` | Yes when staging DAST is enabled | CI staging security checks | Authorized staging target URL for browser security testing. |

### Convert Schematron rules to XSL files

NDR validation is currently run against XML Schemas by applying NDR Schematron rules converted to Schematron Validation Report Language (SVRL) XML Stylesheets (XSL).

**To generate new XSL files:**

- Download the NDR Schematron rules (`.sch` files) and the associated `ndr-functions.xsl` file from https://github.com/niemopen/niem-naming-design-rules.

- Apply the `iso_svrl_for_xslt2.xsl` stylesheet in this projects `/src/main/resources/validation/ndr/` directory to convert Schematron to a stylesheet that generates SVRL.

  See more, including additional stylesheets to assemble included files, at https://github.com/Schematron/stf/tree/master/iso-schematron-xslt2.

**Apply stylesheet in Oxygen**

- Open the Schematron rule file
- Go to `Document` / `Transformation` / `Configure Transformation Scenario`
- Create a new scenario:
  - Select `XML transformation with XSLT`
  - Name the scenario, e.g., "Schematron to SVRL XSL"
  - In the `XSLT` tab, `XSL URL` field, select the `iso_svrl_for_xslt2.xsl` file.
  - In the `Output` tab, change `Output file` to `Prompt for file`.
- Apply the new scenario to the `.sch` file.

**Apply stylesheet via the command line using Saxon jars**

```sh
java net.sf.saxon.Transform -s:source -xsl:stylesheet -o:output
```

- Source: Schematron file
- Stylesheet: `iso_svrl_for_xslt2.xsl`
- Output: Path and filename for results, e.g., `niem-ndr-rules-5.0-ref.xsl`

**Post transform**

- Add the following line to the XSL results to include the `ndr-functions-#.#.xsl` file, with the appropriate NDR version number manually added to the `ndr-functions` filename to support multiple versions:

  `<xsl:include xmlns:sch="http://purl.oclc.org/dsdl/schematron" href="ndr-functions-#.#.xsl"/>`

**Notes**

As mentioned above under the Features > Validation > Conformance Validation section, the following adjustments have been made:

- NDR 3.0: Removed Schematron testing for rules that cannot be evaluated in Schematron and always throw errors.
- NDR 6.0: Older draft rule set with updated URIs and rule numbers is being used until additional support needed for the latest rule set can be added.

### Testing

A separate database schema (`test`) is used for testing purposes.

### CMF Tool

- Run `git submodule update --init --recursive` to use the pinned CMFTool and CMF commits.
- Update `app.cmf` and `app.cmftool` properties in `application.yaml` when changing versions.
- Do not use `--remote` for normal builds; update submodules intentionally and review the resulting gitlink changes.

If the version of CMF has changed during an upgrade to the CMF Tool:

- Update CMF schemas for the CMF validation endpoint under `src/main/resources/validation/cmf`.
- Update the path to the CMF schemas in `NiemValidationService` method `validateCmf()`.
- Update `app.cmf` and `app.cmftool` properties in `application.yaml`.
- Update CMF files used in `src/test/resources`.

**Adjustments**

Comment out the following dependency in `lib-cmf/build.gradle` and `lib-util/build.gradle`:

`testImplementation libs.junit.jupiter`

### Dependencies and plugins

| Library | License | Description |
| ------- | ------- | ----------- |
| [com.github.ben-manes.versions](https://plugins.gradle.org/plugin/com.github.ben-manes.versions) | Apache 2.0 | Gradle plugin that provides tasks for discovering dependency updates. |
| [io.freefair.lombok](https://plugins.gradle.org/plugin/io.freefair.lombok) | MIT | Automatic lombok and delombok configuration |
| [io.spring.dependency-management](https://plugins.gradle.org/plugin/io.spring.dependency-management) | Apache 2.0 | A Gradle plugin that provides Maven-like dependency management functionality |
| [org.springdoc.openapi-gradle-plugin](https://plugins.gradle.org/plugin/org.springdoc.openapi-gradle-plugin) | Apache 2.0 | This plugin generates json OpenAPI description during build time |
| [org.springframework.boot](https://mvnrepository.com/artifact/org.springframework.boot/spring-boot) | Apache 2.0 | Spring Boot makes it easy to create stand-alone, production-grade Spring based Applications that you can "just run". It takes an opinionated view of the Spring platform and third-party libraries so you can get started with minimum configuration. |
| [org.mitre.niem.cmf.cmftool](https://github.com/niemopen/cmftool) | Apache 2.0 | CMFTool is a command-line tool for the developers of NIEM-conforming data exchange specifications using the NIEM Common Model Format (CMF). |
| [com.fasterxml.jackson.core:jackson-core](https://mvnrepository.com/artifact/com.fasterxml.jackson.core/jackson-core) | Apache 2.0 | Core Jackson processing abstractions (aka Streaming API), implementation for JSON |
| [com.fasterxml.jackson.core:jackson-databind](https://mvnrepository.com/artifact/com.fasterxml.jackson.core/jackson-databind) | Apache 2.0 | General data-binding functionality for Jackson: works on core streaming API |
| [com.fasterxml.jackson.dataformat:jackson-dataformat-xml](https://mvnrepository.com/artifact/com.fasterxml.jackson.dataformat/jackson-dataformat-xml) | Apache 2.0 | Data format extension for Jackson to offer alternative support for serializing POJOs as XML and deserializing XML as pojos. |
| [com.fasterxml.jackson.dataformat:jackson-dataformat-csv](https://mvnrepository.com/artifact/com.fasterxml.jackson.dataformat/jackson-dataformat-csv) | Apache 2.0 | Support for reading and writing CSV-encoded data via Jackson abstractions. |
| [com.fasterxml.jackson.dataformat:jackson-dataformats-text](https://mvnrepository.com/artifact/com.fasterxml.jackson.dataformat/jackson-dataformats-text) | Apache 2.0 | |
| [com.fasterxml.jackson.datatype:jackson-datatype-hibernate6](https://mvnrepository.com/artifact/com.fasterxml.jackson.datatype/jackson-datatype-hibernate6) | Apache 2.0 | Add-on module for Jackson (https://github.com/FasterXML/jackson) to support Hibernate (https://hibernate.org/) version 6.x with Jakarta data types. |
| [com.fasterxml.jackson:jackson-bom](https://mvnrepository.com/artifact/com.fasterxml.jackson/jackson-bom) | Apache 2.0 | Bill of Materials pom for getting full, complete set of compatible versions of Jackson components maintained by FasterXML.com |
| [com.github.therapi:therapi-runtime-javadoc](https://mvnrepository.com/artifact/com.github.therapi/therapi-runtime-javadoc-scribe) | Apache 2.0 | Annotation processor that bakes Javadoc comments into your code so they can be accessed at runtime. |
| [commons-io:commons-io](https://mvnrepository.com/artifact/commons-io/commons-io) | Apache 2.0 | The Apache Commons IO library contains utility classes, stream implementations, file filters, file comparators, endian transformation classes, and much more. |
| [net.lingala.zip4j:zip4j](https://mvnrepository.com/artifact/net.lingala.zip4j/zip4j) | Apache 2.0 | Zip4j - A Java library for zip files and streams |
| [net.sf.saxon:Saxon-HE](https://mvnrepository.com/artifact/net.sf.saxon/Saxon-HE) | MPL 2.0 | The XSLT and XQuery Processor |
| [org.apache.commons:commons-csv:1.10.0](https://mvnrepository.com/artifact/org.apache.commons/commons-csv) | Apache 2.0 | The Apache Commons CSV library provides a simple interface for reading and writing CSV files of various types. |
| [org.hibernate.orm:hibernate-envers](https://mvnrepository.com/artifact/org.hibernate.orm/hibernate-envers) | LGPL 2.1 | |
| [org.hibernate.search:hibernate-search-mapper-orm-orm6](https://mvnrepository.com/artifact/org.hibernate.search/hibernate-search-mapper-orm-orm6) | LGPL 2.1 | Hibernate Search integration to Hibernate ORM - ORM6 version |
| [org.hibernate.search:hibernate-search-backend-lucene](https://mvnrepository.com/artifact/org.hibernate.search/hibernate-search-backend-lucene) | LGPL 2.1 | Hibernate Search Backend relying on embedded instances of Lucene |
| [org.json](https://mvnrepository.com/artifact/org.json/json) | Public | ...The files in this package implement JSON encoders/decoders in Java. It also includes the capability to convert between JSON and XML, HTTP headers, Cookies, and CDL.... |
| [org.postgresql:postgresql](https://mvnrepository.com/artifact/org.postgresql/postgresql) | BSD 2-clause | PostgreSQL JDBC Driver Postgresql |
| [org.springdoc:springdoc-openapi-starter-webmvc-ui](https://mvnrepository.com/artifact/org.springdoc/springdoc-openapi-starter-webmvc-ui) | Apache 2.0 | SpringDoc OpenAPI Starter WebMVC UI |
| [org.springframework.boot:spring-boot-starter-actuator](https://mvnrepository.com/artifact/org.springframework.boot/spring-boot-starter-actuator) | Apache 2.0 | Starter for using Spring Boot's Actuator which provides production ready features to help you monitor and manage your application |
| [org.springframework.boot:spring-boot-starter-data-jpa](https://mvnrepository.com/artifact/org.springframework.boot/spring-boot-starter-data-jpa) | Apache 2.0 | Starter for using Spring Data JPA with Hibernate |
| [org.springframework.boot:spring-boot-starter-web](https://mvnrepository.com/artifact/org.springframework.boot/spring-boot-starter-web) | Apache 2.0 | Starter for building web, including RESTful, applications using Spring MVC. Uses Tomcat as the default embedded container |
| [org.springframework.boot:spring-boot-devtool](https://mvnrepository.com/artifact/org.springframework.boot/spring-boot-devtools) | Apache 2.0 | Spring Boot Developer Tools |
| [org.springframework.boot:spring-boot-configuration-processor](https://mvnrepository.com/artifact/org.springframework.boot/spring-boot-configuration-processor) | Apache 2.0 | https://mvnrepository.com/artifact/org.springframework.boot/spring-boot-configuration-processor |
| [com.github.therapi:therapi-runtime-javadoc-scribe](https://mvnrepository.com/artifact/com.github.therapi/therapi-runtime-javadoc-scribe) | Apache 2.0 | Annotation processor that bakes Javadoc comments into your code so they can be accessed at runtime. |
| [org.springframework.boot:spring-boot-starter-test](https://mvnrepository.com/artifact/org.springframework.boot/spring-boot-starter-test) | Apache 2.0 | Starter for testing Spring Boot applications with libraries including JUnit Jupiter, Hamcrest and Mockito |
