
package gov.niem.tools.api.core.cache;

import gov.niem.tools.api.db.version.Version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.web.PagedModel;

/**
 * Verifies lifecycle and modification metadata derivation.
 */
public class CacheMetadataTest {

  @Test
  public void classifiesPublishedAndDraftVersions() {
    Version published = new Version();
    published.setPublished(true);
    Version draft = new Version();

    assertEquals(CacheContext.PUBLISHED, CacheMetadata.contextOf(published));
    assertEquals(CacheContext.DRAFT, CacheMetadata.contextOf(draft));
    assertEquals(CacheContext.MIXED, CacheMetadata.contextOf(List.of(published, draft)));
  }

  @Test
  public void treatsNonPublishedContentAsDraftUntilStagingIsDistinct() {
    Version staged = new Version();

    assertEquals(CacheContext.DRAFT, CacheMetadata.contextOf(staged));
  }

  @Test
  public void usesNewestAuditedModificationDate() {
    Version older = new Version();
    older.setLastModifiedDate(LocalDateTime.of(2026, 10, 1, 12, 0));
    Version newer = new Version();
    newer.setLastModifiedDate(LocalDateTime.of(2026, 10, 2, 12, 0));

    assertEquals(
        LocalDateTime.of(2026, 10, 2, 12, 0).toInstant(ZoneOffset.UTC),
        CacheMetadata.lastModifiedOf(List.of(older, newer)));
    assertNull(CacheMetadata.lastModifiedOf("not a model response"));
  }

  @Test
  public void handlesPagedModelResponses() {
    Version version = new Version();
    version.setLastModifiedDate(LocalDateTime.of(2026, 10, 3, 12, 0));

    PagedModel<Version> page = new PagedModel<>(
        new PageImpl<>(List.of(version), PageRequest.of(0, 1), 1));

    assertEquals(CacheContext.DRAFT, CacheMetadata.contextOf(page));
    assertEquals(
        LocalDateTime.of(2026, 10, 3, 12, 0).toInstant(ZoneOffset.UTC),
        CacheMetadata.lastModifiedOf(page));
  }
}
