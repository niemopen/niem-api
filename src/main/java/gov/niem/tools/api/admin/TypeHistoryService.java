
package gov.niem.tools.api.admin;

import gov.niem.tools.api.core.exceptions.BadRequestException;
import gov.niem.tools.api.db.type.Type;
import gov.niem.tools.api.db.type.TypeService;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Internal read-only queries for historical Type revisions.
 */
@Service
public class TypeHistoryService {

  @PersistenceContext
  private EntityManager entityManager;

  private final TypeService typeService;
  private final String auditSchema;

  /**
   * Creates a history service for the configured database schema.
   *
   * @param typeService service used to resolve the current target type
   * @param auditSchema schema containing the entity and Envers tables
   */
  public TypeHistoryService(TypeService typeService,
      @Value("${spring.jpa.properties.hibernate.default_schema:public}") String auditSchema) {
    this.typeService = typeService;
    this.auditSchema = this.validateSchema(auditSchema);
  }

  /**
   * Return all Envers revisions for one currently persisted type.
   *
   * @param request type identity used to locate the revisions
   * @return revisions in ascending revision order
   * @throws Exception if the target cannot be resolved or the query fails
   */
  @Transactional(readOnly = true)
  public List<TypeHistoryEntry> history(TypeHistoryRequest request) throws Exception {
    Type type = this.findType(request);
    // Envers stores revisions in audit tables, so a native projection preserves deleted or changed
    // historical values that are not available from the current Type entity.
    String auditTable = this.auditSchema + ".type_aud";
    String revisionTable = this.auditSchema + ".revinfo";
    String sql = "SELECT a.id, a.rev, r.revtstmp, a.revtype, a.base_id, a.name, "
        + "a.category, a.derivation, a.pattern, a.definition, a.created_by, "
        + "a.last_modified_by, "
        + "(SELECT ns.prefix || ':' || b.name FROM " + auditTable + " b "
        + "LEFT JOIN " + this.auditSchema + ".namespace ns ON ns.id = b.namespace_id "
        // The base lookup is revision-aware so a later rename does not rewrite older history.
        + "WHERE b.id = a.base_id AND b.rev <= a.rev ORDER BY b.rev DESC LIMIT 1) "
        + "AS base_qname "
        + "FROM " + auditTable + " a "
        + "JOIN " + revisionTable + " r ON r.rev = a.rev "
        + "WHERE a.id = :typeId ORDER BY a.rev";

    @SuppressWarnings("unchecked")
    List<Object[]> revisions = this.entityManager.createNativeQuery(sql)
        .setParameter("typeId", type.getId())
        .getResultList();
    List<TypeHistoryEntry> entries = new ArrayList<>();
    for (Object[] values : revisions) {
      entries.add(this.toEntry(request, values));
    }
    return entries;
  }

  /**
   * Return Envers histories for several currently persisted types.
   *
   * @param requests type identities to query
   * @return one history result for each request
   * @throws Exception if a target cannot be resolved or a query fails
   */
  @Transactional(readOnly = true)
  public List<TypeHistoryResult> historyAll(List<TypeHistoryRequest> requests) throws Exception {
    if (requests == null || requests.isEmpty()) {
      throw new BadRequestException("type history request array must contain at least one request");
    }

    List<TypeHistoryResult> results = new ArrayList<>();
    for (TypeHistoryRequest request : requests) {
      results.add(new TypeHistoryResult(this.target(request), this.history(request)));
    }
    return results;
  }

  /**
   * Validate a history request and resolve its current type.
   *
   * @param request request to validate
   * @return current persisted type
   * @throws Exception if the request is invalid or the type is not found
   */
  private Type findType(TypeHistoryRequest request) throws Exception {
    if (request == null) {
      throw new BadRequestException("type history request is required");
    }
    this.require(request.stewardKey(), "stewardKey");
    this.require(request.modelKey(), "modelKey");
    this.require(request.versionNumber(), "versionNumber");
    this.require(request.typeQname(), "typeQname");
    return this.typeService.findOne(request.stewardKey(), request.modelKey(),
        request.versionNumber(), request.typeQname());
  }

  /**
   * Require a non-blank request field.
   *
   * @param value field value
   * @param field field name used in the error message
   */
  private void require(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new BadRequestException(field + " is required");
    }
  }

  /**
   * Convert one native-query row into the public history representation.
   *
   * @param request request that identifies the target
   * @param values values in the native query's select-list order
   * @return mapped history entry
   */
  private TypeHistoryEntry toEntry(TypeHistoryRequest request, Object[] values) {
    // Keep this positional mapping aligned with the SELECT list above; native queries do not
    // provide the field names that a typed JPA projection would expose.
    return new TypeHistoryEntry(
        this.target(request),
        ((Number) values[1]).longValue(),
        ((Number) values[2]).longValue(),
        this.revisionType(((Number) values[3]).shortValue()),
        ((Number) values[0]).longValue(),
        request.typeQname(),
        this.longValue(values[4]),
        (String) values[12],
        this.enumValue(Type.Category.class, (String) values[6]),
        this.enumValue(Type.Derivation.class, (String) values[7]),
        this.enumValue(Type.Pattern.class, (String) values[8]),
        (String) values[9],
        (String) values[10],
        (String) values[11]);
  }

  /**
   * Convert an optional numeric query value to a long.
   *
   * @param value nullable numeric query value
   * @return converted value or {@code null}
   */
  private Long longValue(Object value) {
    return value == null ? null : ((Number) value).longValue();
  }

  /**
   * Convert an optional database enum name to its Java enum value.
   *
   * @param <T> enum type
   * @param enumClass enum class to use
   * @param value nullable enum name
   * @return converted enum value or {@code null}
   */
  private <T extends Enum<T>> T enumValue(Class<T> enumClass, String value) {
    return value == null ? null : Enum.valueOf(enumClass, value);
  }

  /**
   * Convert the Envers numeric revision type to a readable operation name.
   *
   * @param value Envers revision type
   * @return readable revision operation
   */
  private String revisionType(short value) {
    return switch (value) {
      case 0 -> "ADD";
      case 1 -> "MOD";
      case 2 -> "DEL";
      default -> "UNKNOWN";
    };
  }

  /**
   * Validate the schema identifier before interpolating it into native SQL.
   *
   * @param schema configured database schema
   * @return validated schema
   */
  private String validateSchema(String schema) {
    // Schema names are interpolated into SQL identifiers and therefore cannot be bind parameters.
    if (!"public".equals(schema) && !"test".equals(schema)) {
      throw new IllegalArgumentException("Unsupported audit schema: " + schema);
    }
    return schema;
  }

  /**
   * Format a stable path-like target identifier for output and diagnostics.
   *
   * @param request type identity
   * @return formatted target identifier
   */
  private String target(TypeHistoryRequest request) {
    return String.format("%s/%s/%s/%s", request.stewardKey(), request.modelKey(),
        request.versionNumber(), request.typeQname());
  }

}
