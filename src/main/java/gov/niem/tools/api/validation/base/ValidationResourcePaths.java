
package gov.niem.tools.api.validation.base;

/**
 * Classpath locations for bundled validation resources.
 *
 * <p>Keeping these paths together prevents package and resource refactors from leaving
 * validators pointed at stale locations.</p>
 */
public final class ValidationResourcePaths {

  /** The XML Catalog schema used by standalone catalog validation. */
  public static final String XML_CATALOG_SCHEMA = "validation/xml/catalog/catalog.xsd";

  /** The root of the bundled NIEM CMF schemas. */
  public static final String NIEM_CMF = "validation/niem/cmf";

  /** The root of the bundled NIEM message-catalog schemas. */
  public static final String NIEM_MESSAGE_CATALOG = "validation/niem/message-catalog";

  /** The root of the bundled NIEM NDR stylesheets. */
  public static final String NIEM_NDR = "validation/niem/ndr";

  private ValidationResourcePaths() {
    // Utility class.
  }
}
