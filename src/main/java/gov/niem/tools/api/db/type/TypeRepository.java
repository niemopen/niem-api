package gov.niem.tools.api.db.type;

import gov.niem.tools.api.db.component.ComponentRepository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository interface for finding and managing types in the database.
 */
public interface TypeRepository extends ComponentRepository<Type> {

  long countByNamespace_IdAndCategory(long namespaceId, Type.Category category);

  long countByNamespace_Version_IdAndCategory(long versionId, Type.Category category);

  List<Type> findAllByBase_Id(long baseId);

  List<Type> findAllByNamespace_Version_Id(long versionId);

  List<Type> findAllByNamespace_Id(long namespaceId);

  /**
   * Loads a type while holding a database write lock for a controlled edit.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select type from Type type where type.id = :id")
  Optional<Type> findForEditById(@Param("id") Long id);

}
