
package gov.niem.tools.api.core.cache;

import gov.niem.tools.api.db.base.BaseEntity;
import gov.niem.tools.api.db.base.BaseVersionEntity;
import gov.niem.tools.api.db.version.Version;

import java.lang.reflect.Array;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpEntity;
import org.springframework.http.ResponseEntity;

/**
 * Derives cache metadata from response values without changing their serialized form.
 */
public final class CacheMetadata {

  public static final String CACHE_CONTEXT_HEADER = "X-NIEM-Cache-Context";

  private CacheMetadata() {
  }

  /**
   * Determines the lifecycle context represented by a response value.
   *
   * <p>Until a separate lifecycle field exists, non-published versions include staged content
   * in the draft context. A response containing both published and draft content is mixed.
   */
  public static CacheContext contextOf(Object value) {
    EnumSet<CacheContext> contexts = EnumSet.noneOf(CacheContext.class);
    collectContexts(value, contexts);
    if (contexts.contains(CacheContext.PUBLISHED) && contexts.contains(CacheContext.DRAFT)) {
      return CacheContext.MIXED;
    }
    if (contexts.size() == 1) {
      return contexts.iterator().next();
    }
    return CacheContext.UNKNOWN;
  }

  /**
   * Finds the newest audited modification date represented by a response value.
   */
  public static Instant lastModifiedOf(Object value) {
    LocalDateTime lastModified = newestModification(value);
    if (lastModified == null) {
      return null;
    }
    return lastModified.toInstant(ZoneOffset.UTC);
  }

  private static void collectContexts(Object value, EnumSet<CacheContext> contexts) {
    if (value == null || contexts.contains(CacheContext.UNKNOWN)) {
      return;
    }
    if (value instanceof ResponseEntity<?> response) {
      collectContexts(response.getBody(), contexts);
      return;
    }
    if (value instanceof HttpEntity<?> entity) {
      collectContexts(entity.getBody(), contexts);
      return;
    }
    if (value instanceof Page<?> page) {
      collectContexts(page.getContent(), contexts);
      return;
    }
    if (value instanceof PagedModel<?> page) {
      collectContexts(page.getContent(), contexts);
      return;
    }
    if (value instanceof Iterable<?> iterable) {
      for (Object item : iterable) {
        collectContexts(item, contexts);
      }
      return;
    }
    if (value instanceof Optional<?> optional) {
      optional.ifPresent(item -> collectContexts(item, contexts));
      return;
    }
    if (value.getClass().isArray()) {
      for (int index = 0; index < Array.getLength(value); index++) {
        collectContexts(Array.get(value, index), contexts);
      }
      return;
    }
    if (value instanceof Version version) {
      contexts.add(version.isPublished() ? CacheContext.PUBLISHED : CacheContext.DRAFT);
      return;
    }
    if (value instanceof BaseVersionEntity<?> entity) {
      Version version = entity.getVersion();
      if (version != null) {
        contexts.add(version.isPublished() ? CacheContext.PUBLISHED : CacheContext.DRAFT);
      }
      else {
        contexts.add(CacheContext.UNKNOWN);
      }
      return;
    }
    contexts.add(CacheContext.UNKNOWN);
  }

  private static LocalDateTime newestModification(Object value) {
    if (value == null) {
      return null;
    }
    if (value instanceof ResponseEntity<?> response) {
      return newestModification(response.getBody());
    }
    if (value instanceof HttpEntity<?> entity) {
      return newestModification(entity.getBody());
    }
    if (value instanceof Page<?> page) {
      return newestModification(page.getContent());
    }
    if (value instanceof PagedModel<?> page) {
      return newestModification(page.getContent());
    }
    if (value instanceof Iterable<?> iterable) {
      LocalDateTime newest = null;
      for (Object item : iterable) {
        newest = max(newest, newestModification(item));
      }
      return newest;
    }
    if (value instanceof Optional<?> optional) {
      return optional.map(CacheMetadata::newestModification).orElse(null);
    }
    if (value.getClass().isArray()) {
      LocalDateTime newest = null;
      for (int index = 0; index < Array.getLength(value); index++) {
        newest = max(newest, newestModification(Array.get(value, index)));
      }
      return newest;
    }
    if (value instanceof BaseEntity entity) {
      return entity.getLastModifiedDate();
    }
    return null;
  }

  private static LocalDateTime max(LocalDateTime first, LocalDateTime second) {
    if (first == null) {
      return second;
    }
    if (second == null) {
      return first;
    }
    return first.isAfter(second) ? first : second;
  }
}
