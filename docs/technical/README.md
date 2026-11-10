
# Technical Documentation

This directory contains maintained technical documentation for developers and operators of the NIEM API. It explains current architecture, supported workflows, operational boundaries, and known implementation limitations.

## Documents

- [Architecture](architecture.md) covers the application stack, package boundaries, and build projects.
- [Data Model](data-model.md) covers the persistence hierarchy, entity relationships, auditing, serialization, and migration links.
- [API Surface](api-surface.md) covers route families, response behavior, formats, and the read-only write boundary.
- [Transformation](transformation.md) covers CMF, XSD, JSON Schema, RDF, ZIP handling, and CMFTool integration.
- [Migration](migration.md) covers stored-version migration, dependency closure, reports, and current limitations.
- [Validation](validation.md) covers XML, XSD, CMF, catalog, message-catalog, and NDR validation.
- [Search](search.md) covers Lucene indexing, analyzers, search filters, and operational limitations.
- [Resource And Upload Safety](resource-and-upload-safety.md) covers untrusted files, archives, XML resources, temporary paths, logging, and resource controls.
- [Development And Operations](development-and-operations.md) covers profiles, environment variables, build commands, packaging, deployment checks, and operational procedures.
- [Testing](testing.md) covers Java tests, HTTP request checks, reports, golden files, CI checks, and test limitations.
- [Model QA](model-qa.md) covers the scoped read-only model-QA routes, rules, reports, and limitations.
