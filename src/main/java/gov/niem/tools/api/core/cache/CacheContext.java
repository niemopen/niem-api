
package gov.niem.tools.api.core.cache;

/**
 * Lifecycle context represented by a read response.
 */
public enum CacheContext {
  PUBLISHED("published"),
  DRAFT("draft"),
  MIXED("mixed"),
  UNKNOWN("unknown");

  private final String value;

  CacheContext(String value) {
    this.value = value;
  }

  @Override
  public String toString() {
    return this.value;
  }
}
