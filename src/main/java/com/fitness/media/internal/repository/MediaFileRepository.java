package com.fitness.media.internal.repository;

import com.fitness.media.api.MediaPurpose;
import com.fitness.media.api.MediaStatus;
import com.fitness.media.internal.domain.MediaFile;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface MediaFileRepository extends JpaRepository<MediaFile, UUID> {

    /**
     * The daily retention job (docs/21 §21.6). Oldest first and paged, so a backlog is worked
     * through over several runs instead of becoming one enormous transaction.
     */
    @Query("""
            SELECT file
              FROM MediaFile file
             WHERE file.status = com.fitness.media.api.MediaStatus.UPLOADED
               AND file.expiresAt IS NOT NULL
               AND file.expiresAt <= :now
             ORDER BY file.expiresAt ASC
            """)
    List<MediaFile> findExpired(@Param("now") Instant now, Pageable pageable);

    /** The seven-day warning, and only for files that have not been warned about already. */
    @Query("""
            SELECT file
              FROM MediaFile file
             WHERE file.status = com.fitness.media.api.MediaStatus.UPLOADED
               AND file.expiresAt IS NOT NULL
               AND file.expiresAt <= :threshold
               AND file.expiresAt > :now
               AND file.expiryWarningSentAt IS NULL
             ORDER BY file.expiresAt ASC
            """)
    List<MediaFile> findExpiringSoon(
            @Param("now") Instant now, @Param("threshold") Instant threshold, Pageable pageable);

    /** docs/11 §11.4: a link that was issued and never used still left an object behind. */
    @Query("""
            SELECT file
              FROM MediaFile file
             WHERE file.status = com.fitness.media.api.MediaStatus.PENDING_UPLOAD
               AND file.createdAt <= :cutoff
             ORDER BY file.createdAt ASC
            """)
    List<MediaFile> findAbandoned(@Param("cutoff") Instant cutoff, Pageable pageable);

    /**
     * The per-month allowance of docs/11 §11.3, counted where the storage is.
     *
     * <p>Deleted files count. The limit exists to bound what one person can push into the store in a
     * month, and deleting a video afterwards does not give the bandwidth back.
     */
    @Query("""
            SELECT COUNT(file)
              FROM MediaFile file
             WHERE file.ownerUserId = :ownerUserId
               AND file.purpose = :purpose
               AND file.status <> com.fitness.media.api.MediaStatus.PENDING_UPLOAD
               AND file.uploadedAt IS NOT NULL
               AND file.uploadedAt >= :since
            """)
    long countUploadedSince(
            @Param("ownerUserId") UUID ownerUserId,
            @Param("purpose") MediaPurpose purpose,
            @Param("since") Instant since);

    List<MediaFile> findByOwnerUserIdAndStatusNot(UUID ownerUserId, MediaStatus status);

    /** docs/21 §21.1: an erased account leaves no record behind, tombstones included. */
    @Modifying
    @Query("DELETE FROM MediaFile file WHERE file.ownerUserId = :ownerUserId")
    int deleteByOwnerUserId(@Param("ownerUserId") UUID ownerUserId);

    /**
     * docs/13 §13.1: files and bytes currently held. Only {@code UPLOADED} — a deleted file keeps its
     * record so a session can say "video deleted", and counting those would report storage that is not
     * being paid for.
     */
    @Query("""
            SELECT COUNT(file) AS fileCount, COALESCE(SUM(file.sizeBytes), 0) AS totalBytes
              FROM MediaFile file
             WHERE file.status = com.fitness.media.api.MediaStatus.UPLOADED
            """)
    StorageTotalsRow storageTotals();

    /**
     * The two numbers, named.
     *
     * <p>A projection rather than {@code Object[]}: a multi-value select returns a <em>list</em> of
     * rows, so an {@code Object[]} return type hands back an array whose single element is the row —
     * and the cast to {@code Number} then fails at runtime, which is where this went before anybody
     * called it. Names cannot be got wrong the same way.
     */
    interface StorageTotalsRow {

        long getFileCount();

        long getTotalBytes();
    }
}
