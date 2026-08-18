package com.fitness.media.internal.repository;

import com.fitness.media.api.MediaPurpose;
import com.fitness.media.api.MediaStatus;
import com.fitness.media.internal.domain.MediaFile;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

/** The only way into the table of this module. */
@Repository
@RequiredArgsConstructor
public class MediaStore {

    private final MediaFileRepository files;

    public Optional<MediaFile> findById(UUID mediaFileId) {
        return files.findById(mediaFileId);
    }

    /** A file that is not this person's is reported as absent, never as forbidden. */
    public Optional<MediaFile> findOwnedBy(UUID mediaFileId, UUID ownerUserId) {
        return files.findById(mediaFileId).filter(file -> file.ownedBy(ownerUserId));
    }

    public MediaFile save(MediaFile file) {
        return files.save(file);
    }

    public List<MediaFile> findExpired(Instant now, int batchSize) {
        return files.findExpired(now, PageRequest.of(0, Math.max(1, batchSize)));
    }

    public List<MediaFile> findExpiringSoon(Instant now, Instant threshold, int batchSize) {
        return files.findExpiringSoon(now, threshold, PageRequest.of(0, Math.max(1, batchSize)));
    }

    public List<MediaFile> findAbandoned(Instant cutoff, int batchSize) {
        return files.findAbandoned(cutoff, PageRequest.of(0, Math.max(1, batchSize)));
    }

    public long countUploadedSince(UUID ownerUserId, MediaPurpose purpose, Instant since) {
        return files.countUploadedSince(ownerUserId, purpose, since);
    }

    /** Everything of one person's that still has an object behind it, for account deletion. */
    public List<MediaFile> findLiveFilesOf(UUID ownerUserId) {
        return files.findByOwnerUserIdAndStatusNot(ownerUserId, MediaStatus.DELETED);
    }

    /**
     * Drops every record belonging to one person, tombstones included (docs/21 §21.1). Called only
     * after the objects behind them are gone, so this removes bookkeeping rather than files.
     */
    public int eraseRecordsOf(UUID ownerUserId) {
        return files.deleteByOwnerUserId(ownerUserId);
    }

    /** docs/13 §13.1: the storage bill, as two numbers. */
    public com.fitness.media.api.StorageTotals storageTotals() {
        Object[] totals = files.storageTotals();
        return new com.fitness.media.api.StorageTotals(
                ((Number) totals[0]).longValue(),
                totals[1] == null ? 0L : ((Number) totals[1]).longValue());
    }
}
