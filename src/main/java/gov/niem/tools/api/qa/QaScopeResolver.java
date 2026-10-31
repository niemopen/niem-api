package gov.niem.tools.api.qa;

import gov.niem.tools.api.core.exceptions.BadRequestException;
import gov.niem.tools.api.db.namespace.Namespace;
import gov.niem.tools.api.db.namespace.NamespaceService;
import gov.niem.tools.api.db.type.Type;
import gov.niem.tools.api.db.type.TypeService;
import gov.niem.tools.api.db.version.Version;
import gov.niem.tools.api.db.version.VersionService;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Resolves user-facing QA scopes into persisted type candidates.
 */
@Component
public class QaScopeResolver {

  private final TypeService typeService;
  private final VersionService versionService;
  private final NamespaceService namespaceService;

  /**
   * Create a resolver using the existing model lookup services.
   */
  public QaScopeResolver(TypeService typeService, VersionService versionService,
      NamespaceService namespaceService) {
    this.typeService = typeService;
    this.versionService = versionService;
    this.namespaceService = namespaceService;
  }

  /**
   * Resolve the type candidates for a scope.
   */
  public List<Type> resolve(QaScope scope) throws Exception {
    this.validate(scope);

    List<Type> candidates = new ArrayList<>();
    switch (scope.kind()) {
      case database:
        candidates.addAll(this.typeService.repository().findAll());
        break;
      case model:
        candidates.addAll(this.findByModel(scope));
        break;
      case version:
        candidates.addAll(this.findByVersion(scope));
        break;
      case namespace:
        candidates.addAll(this.findByNamespace(scope));
        break;
      case entity:
      case field:
        candidates.add(this.typeService.findOne(
            scope.stewardKey(), scope.modelKey(), scope.version(), scope.entity()));
        break;
      default:
        throw new BadRequestException("Unsupported QA scope");
    }

    candidates.sort(Comparator
        .comparing(Type::getVersionNumber, Comparator.nullsFirst(String::compareTo))
        .thenComparing(Type::getPrefix, Comparator.nullsFirst(String::compareTo))
        .thenComparing(Type::getName, Comparator.nullsFirst(String::compareTo)));
    return candidates;
  }

  private List<Type> findByModel(QaScope scope) throws Exception {
    List<Type> candidates = new ArrayList<>();
    for (Version version : this.versionService.findByModel(scope.stewardKey(), scope.modelKey())) {
      candidates.addAll(this.typeService.repository()
          .findAllByNamespace_Version_Id(version.getId()));
    }
    return candidates;
  }

  private List<Type> findByVersion(QaScope scope) {
    Version version = this.versionService.findOne(
        scope.stewardKey(), scope.modelKey(), scope.version());
    return this.typeService.repository().findAllByNamespace_Version_Id(version.getId());
  }

  private List<Type> findByNamespace(QaScope scope) {
    Version version = this.versionService.findOne(
        scope.stewardKey(), scope.modelKey(), scope.version());
    Namespace namespace = this.namespaceService.findOne(version, scope.namespace());
    return this.typeService.repository().findAllByNamespace_Id(namespace.getId());
  }

  private void validate(QaScope scope) {
    if (scope == null || scope.kind() == null) {
      throw new BadRequestException("scope.kind is required");
    }

    switch (scope.kind()) {
      case database:
        this.rejectField(scope);
        break;
      case model:
        this.require(scope.stewardKey(), "scope.stewardKey");
        this.require(scope.modelKey(), "scope.modelKey");
        this.rejectField(scope);
        break;
      case version:
        this.requireVersionFields(scope);
        this.rejectField(scope);
        break;
      case namespace:
        this.requireVersionFields(scope);
        this.require(scope.namespace(), "scope.namespace");
        this.rejectField(scope);
        break;
      case entity:
        this.requireVersionFields(scope);
        this.require(scope.namespace(), "scope.namespace");
        this.require(scope.entity(), "scope.entity");
        this.rejectField(scope);
        break;
      case field:
        this.requireVersionFields(scope);
        this.require(scope.namespace(), "scope.namespace");
        this.require(scope.entity(), "scope.entity");
        this.require(scope.field(), "scope.field");
        break;
      default:
        throw new BadRequestException("Unsupported QA scope");
    }
  }

  private void requireVersionFields(QaScope scope) {
    this.require(scope.stewardKey(), "scope.stewardKey");
    this.require(scope.modelKey(), "scope.modelKey");
    this.require(scope.version(), "scope.version");
  }

  private void require(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new BadRequestException(field + " is required");
    }
  }

  private void rejectField(QaScope scope) {
    if (scope.field() != null) {
      throw new BadRequestException("scope.field is only valid for field scope");
    }
  }

}
