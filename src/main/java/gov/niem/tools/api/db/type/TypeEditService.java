
package gov.niem.tools.api.db.type;

import gov.niem.tools.api.core.exceptions.BadRequestException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Internal service for controlled edits to persisted types.
 *
 * <p>This service intentionally has no controller. It is used by the administrative command-line
 * harness and must not be called from application startup or a public request path.
 */
@Service
public class TypeEditService {

  private static final Set<String> EDITABLE_FIELDS = Set.of(
      "base", "definition", "category", "derivation", "pattern");

  private final TypeService typeService;

  /**
   * Creates the internal type-edit service.
   *
   * @param typeService service used to resolve and persist types
   */
  public TypeEditService(TypeService typeService) {
    this.typeService = typeService;
  }

  /**
   * Validate a patch and return its proposed result without changing the database.
   */
  @Transactional(readOnly = true)
  public TypeEditResult preview(TypeEditRequest request) throws Exception {
    return this.edit(request, true);
  }

  /**
   * Apply a validated patch in one transaction.
   */
  @Transactional(rollbackFor = Exception.class)
  public TypeEditResult apply(TypeEditRequest request) throws Exception {
    return this.edit(request, false);
  }

  /**
   * Preview several requests without changing the database.
   */
  @Transactional(readOnly = true)
  public TypeEditBatchResult previewAll(List<TypeEditRequest> requests) throws Exception {
    this.validateBatch(requests);
    List<TypeEditResult> results = new ArrayList<>();
    List<TypeEditBatchError> errors = new ArrayList<>();
    for (int index = 0; index < requests.size(); index++) {
      TypeEditRequest request = requests.get(index);
      try {
        results.add(this.edit(request, true));
      }
      catch (Exception exception) {
        // Preview mode validates every entry so one bad request does not hide later errors.
        errors.add(new TypeEditBatchError(index, this.target(request),
            exception.getClass().getSimpleName(), exception.getMessage()));
      }
    }
    return new TypeEditBatchResult(true, requests.size(), results, errors);
  }

  /**
   * Apply several requests as one transaction.
   */
  @Transactional(rollbackFor = Exception.class)
  public List<TypeEditResult> applyAll(List<TypeEditRequest> requests) throws Exception {
    this.validateBatch(requests);
    // The transaction makes a partially applied repair batch impossible when any request fails.
    List<TypeEditResult> results = new ArrayList<>();
    for (TypeEditRequest request : requests) {
      results.add(this.edit(request, false));
    }
    return results;
  }

  /**
   * Validate, compare, resolve, and optionally apply one type patch.
   *
   * @param request patch request
   * @param dryRun whether to skip persistence
   * @return before-and-after result
   * @throws Exception if validation, lookup, or persistence fails
   */
  private TypeEditResult edit(TypeEditRequest request, boolean dryRun) throws Exception {
    this.validateRequest(request);
    Map<String, Object> changes = this.normalizeFields(request.changes(), "changes");
    Map<String, Object> expected = this.normalizeFields(request.expected(), "expected");

    if (changes.isEmpty()) {
      throw new BadRequestException("changes must contain at least one field");
    }
    for (String field : changes.keySet()) {
      if (!expected.containsKey(field)) {
        throw new BadRequestException("expected." + field + " is required");
      }
    }
    for (String field : expected.keySet()) {
      if (!changes.containsKey(field)) {
        throw new BadRequestException("expected contains a field that is not being changed: "
            + field);
      }
    }

    Type type = this.typeService.findOne(request.stewardKey(), request.modelKey(),
        request.versionNumber(), request.typeQname());
    if (!dryRun) {
      // Lock after resolving the user-facing identifier so the expected value is checked against
      // the row that will actually be updated
      type = this.typeService.repository().findForEditById(type.getId())
          .orElseThrow(() -> new IllegalStateException(
              "Type disappeared while acquiring edit lock"));
    }

    Map<String, Object> before = this.currentValues(type, changes.keySet());
    // The expected map is the optimistic concurrency check for every requested field
    this.assertExpectedValues(expected, before, request, changes);

    // Resolve references only after the target and its expected values have been validated
    Map<String, Object> normalizedChanges = this.resolveChanges(type, changes, request);
    if (!dryRun) {
      this.applyChanges(type, normalizedChanges, request);
      this.typeService.repository().saveAndFlush(type);
    }

    Map<String, Object> after = new LinkedHashMap<>(before);
    after.putAll(normalizedChanges);
    return new TypeEditResult(this.target(request), dryRun, before, after);
  }

  /**
   * Validate the required identity fields of one request.
   *
   * @param request request to validate
   */
  private void validateRequest(TypeEditRequest request) {
    if (request == null) {
      throw new BadRequestException("type edit request is required");
    }
    this.require(request.stewardKey(), "stewardKey");
    this.require(request.modelKey(), "modelKey");
    this.require(request.versionNumber(), "versionNumber");
    this.require(request.typeQname(), "typeQname");
  }

  /**
   * Require at least one request in a batch.
   *
   * @param requests batch to validate
   */
  private void validateBatch(List<TypeEditRequest> requests) {
    if (requests == null || requests.isEmpty()) {
      throw new BadRequestException("type edit request array must contain at least one request");
    }
  }

  /**
   * Format a request target for diagnostics.
   *
   * @param request request to format
   * @return path-like target or {@code null} for a null request
   */
  private String target(TypeEditRequest request) {
    if (request == null) {
      return null;
    }
    return String.format("%s/%s/%s/%s", request.stewardKey(), request.modelKey(),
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
   * Whitelist, copy, and normalize a request field map.
   *
   * @param values fields supplied by the request
   * @param mapName map name used in validation messages
   * @return normalized fields in request order
   */
  private Map<String, Object> normalizeFields(Map<String, Object> values, String mapName) {
    // Validate and copy fields before any entity lookup or reference resolution occurs.
    Map<String, Object> normalized = new LinkedHashMap<>();
    for (Map.Entry<String, Object> entry : values.entrySet()) {
      String field = entry.getKey();
      if (!EDITABLE_FIELDS.contains(field)) {
        throw new BadRequestException(mapName + " contains unsupported field: " + entry.getKey());
      }
      if (normalized.containsKey(field)) {
        throw new BadRequestException(mapName + " contains duplicate field: " + field);
      }
      normalized.put(field, this.normalizeValue(field, entry.getValue()));
    }
    return normalized;
  }

  /**
   * Validate and normalize one editable field value.
   *
   * @param field editable field name
   * @param value proposed value
   * @return normalized value
   */
  private Object normalizeValue(String field, Object value) {
    if (value == null) {
      if ("category".equals(field)) {
        throw new BadRequestException("category cannot be null");
      }
      return null;
    }
    if ("base".equals(field) || "definition".equals(field)) {
      if (!(value instanceof String) || ((String) value).isBlank()) {
        throw new BadRequestException(field + " must be a non-empty string or null");
      }
      return value;
    }
    if ("category".equals(field)) {
      return this.enumValue(Type.Category.class, field, value);
    }
    if ("derivation".equals(field)) {
      return this.enumValue(Type.Derivation.class, field, value);
    }
    if ("pattern".equals(field)) {
      return this.enumValue(Type.Pattern.class, field, value);
    }
    return value;
  }

  /**
   * Convert a request value to a named enum constant.
   *
   * @param <T> enum type
   * @param enumClass enum class to use
   * @param field field name used in validation messages
   * @param value requested enum value
   * @return converted enum constant
   */
  private <T extends Enum<T>> T enumValue(Class<T> enumClass, String field, Object value) {
    if (value instanceof Enum<?> enumValue) {
      value = enumValue.name();
    }
    if (!(value instanceof String)) {
      throw new BadRequestException(field + " must be a valid enum name");
    }
    try {
      return Enum.valueOf(enumClass, (String) value);
    }
    catch (IllegalArgumentException exception) {
      throw new BadRequestException(field + " must be a valid enum name");
    }
  }

  /**
   * Read the current values for the requested fields.
   *
   * @param type target type
   * @param fields fields to read
   * @return current values in field order
   */
  private Map<String, Object> currentValues(Type type, Set<String> fields) {
    Map<String, Object> current = new LinkedHashMap<>();
    for (String field : fields) {
      current.put(field, this.currentValue(type, field));
    }
    return current;
  }

  /**
   * Read one supported field from a type.
   *
   * @param type target type
   * @param field supported field name
   * @return current field value
   */
  private Object currentValue(Type type, String field) {
    return switch (field) {
      case "base" -> type.getBase() == null ? null : this.scopedQname(type.getBase());
      case "definition" -> type.getDefinition();
      case "category" -> type.getCategory();
      case "derivation" -> type.getDerivation();
      case "pattern" -> type.getPattern();
      default -> throw new BadRequestException("Unsupported type field: " + field);
    };
  }

  /**
   * Enforce the expected-value concurrency checks for a patch.
   *
   * @param expected values supplied by the request
   * @param before values read from the target
   * @param request request being applied
   * @param changes proposed replacements
   */
  private void assertExpectedValues(Map<String, Object> expected, Map<String, Object> before,
      TypeEditRequest request, Map<String, Object> changes) {
    for (Map.Entry<String, Object> entry : expected.entrySet()) {
      if (!Objects.equals(entry.getValue(), before.get(entry.getKey()))) {
        throw new IllegalStateException(String.format(
            "Expected current value for field %s did not match for version %s, type %s; "
                + "expected %s but found %s; proposed new value: %s",
            entry.getKey(), request.versionNumber(), request.typeQname(), entry.getValue(),
            before.get(entry.getKey()), changes.get(entry.getKey())));
      }
    }
  }

  /**
   * Resolve reference fields and reject inheritance cycles.
   *
   * @param type target type
   * @param changes normalized proposed changes
   * @param request request containing the target scope
   * @return changes with resolved reference values
   * @throws Exception if a referenced type cannot be found
   */
  private Map<String, Object> resolveChanges(Type type, Map<String, Object> changes,
      TypeEditRequest request) throws Exception {
    Map<String, Object> resolved = new LinkedHashMap<>();
    for (Map.Entry<String, Object> entry : changes.entrySet()) {
      if ("base".equals(entry.getKey()) && entry.getValue() != null) {
        Type base = this.typeService.findOne(request.stewardKey(), request.modelKey(),
            request.versionNumber(), (String) entry.getValue());
        this.assertNoBaseCycle(type, base);
        resolved.put(entry.getKey(), this.scopedQname(base));
      }
      else {
        resolved.put(entry.getKey(), entry.getValue());
      }
    }
    return resolved;
  }

  /**
   * Reject a proposed base relationship that would create an inheritance cycle.
   *
   * @param type type being edited
   * @param base proposed base type
   */
  private void assertNoBaseCycle(Type type, Type base) {
    // Check both the proposed target and any pre-existing cycle in the traversed base chain.
    Type current = base;
    Set<Long> visited = new HashSet<>();
    while (current != null && visited.add(current.getId())) {
      if (Objects.equals(current.getId(), type.getId())) {
        throw new BadRequestException("base would create a type inheritance cycle");
      }
      current = current.getBase();
    }
    if (current != null) {
      throw new BadRequestException("base chain contains an inheritance cycle");
    }
  }

  /**
   * Build a namespace-qualified name without using the schema-sensitive SQL formula.
   *
   * @param type type to format
   * @return scoped QName
   */
  private String scopedQname(Type type) {
    // Do not use Component.qname here; its SQL formula is not schema-qualified in test databases
    return type.getNamespace().getPrefix() + ":" + type.getName();
  }

  /**
   * Assign validated changes to the managed type entity.
   *
   * @param type managed target type
   * @param changes normalized changes
   * @param request request containing the target scope
   * @throws Exception if a referenced base type cannot be found
   */
  private void applyChanges(Type type, Map<String, Object> changes, TypeEditRequest request)
      throws Exception {
    // Only canonical field names reach this method after whitelist validation
    for (Map.Entry<String, Object> entry : changes.entrySet()) {
      switch (entry.getKey()) {
        case "base" -> type.setBase(entry.getValue() == null ? null
            : this.typeService.findOne(request.stewardKey(), request.modelKey(),
                request.versionNumber(), (String) entry.getValue()));
        case "definition" -> type.setDefinition((String) entry.getValue());
        case "category" -> type.setCategory((Type.Category) entry.getValue());
        case "derivation" -> type.setDerivation((Type.Derivation) entry.getValue());
        case "pattern" -> type.setPattern((Type.Pattern) entry.getValue());
        default -> throw new BadRequestException("Unsupported type field: " + entry.getKey());
      }
    }
  }

}
