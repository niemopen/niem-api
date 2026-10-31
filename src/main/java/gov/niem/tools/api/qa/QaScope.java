package gov.niem.tools.api.qa;

/**
 * User-facing scope for a model QA run.
 */
public record QaScope(
    Kind kind,
    String stewardKey,
    String modelKey,
    String version,
    String namespace,
    String entity,
    String field) {

  /**
   * Supported QA scope levels.
   */
  public enum Kind {
    database,
    model,
    version,
    namespace,
    entity,
    field
  }

  /**
   * Return a stable human-readable label for this scope.
   */
  public String label() {
    return switch (this.kind) {
      case database -> "database";
      case model -> String.format("%s/%s", this.stewardKey, this.modelKey);
      case version -> String.format("%s/%s/%s", this.stewardKey, this.modelKey, this.version);
      case namespace -> String.format("%s/%s/%s/%s",
          this.stewardKey, this.modelKey, this.version, this.namespace);
      case entity -> String.format("%s/%s/%s/%s/%s",
          this.stewardKey, this.modelKey, this.version, this.namespace, this.entity);
      case field -> String.format("%s/%s/%s/%s/%s#%s",
          this.stewardKey, this.modelKey, this.version, this.namespace, this.entity,
          this.field);
    };
  }

}
