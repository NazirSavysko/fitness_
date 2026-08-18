package com.fitness.media.internal.service;

import com.fitness.configuration.properties.MediaProperties;
import com.fitness.media.api.event.MediaExpiringSoon;
import com.fitness.media.internal.domain.MediaFile;
import com.fitness.media.internal.repository.MediaStore;
import com.fitness.media.internal.storage.ObjectStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The three daily jobs of docs/21 §21.6, as ordinary methods so they can be run and asserted on
 * without a scheduler.
 *
 * <p>All three are idempotent, and all three had to be: they run daily, they can fail halfway, and
 * the second run must finish the job rather than double-count it. What makes them idempotent is that
 * each works from the state it wants to change — an expired file that is already {@code DELETED} is
 * not in the query, so a second pass sees nothing to do.
 *
 * <p>Every one is batched. A year of neglected retention is not a reason to open one transaction over
 * fifty thousand files.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MediaRetentionService {

    private final MediaStore store;
    private final MediaService media;
    private final MediaProperties limits;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    /**
     * docs/11 §11.3: an expired video is removed and the session shows "video deleted" in place of
     * the player. <strong>The set is never touched.</strong> The training record is the thing this
     * product exists to keep; the video was an attachment to it.
     */
    @Transactional
    public int deleteExpired() {
        Instant now = clock.instant();
        List<MediaFile> expired = store.findExpired(now, limits.cleanupBatchSize());
        int deleted = 0;
        for (MediaFile file : expired) {
            if (removeQuietly(file, "expired")) {
                deleted++;
            }
        }
        if (deleted > 0) {
            log.info("Deleted {} expired file(s) of {} due", deleted, expired.size());
        }
        return deleted;
    }

    /**
     * docs/11 §11.3: seven days' notice. The marker on the row is what keeps this from being seven
     * notifications — a daily job with no memory tells somebody about the same video every morning
     * for a week.
     */
    @Transactional
    public int warnAboutExpiring() {
        Instant now = clock.instant();
        Instant threshold = now.plus(Duration.ofDays(limits.expiryWarningDays()));
        List<MediaFile> expiring = store.findExpiringSoon(now, threshold, limits.cleanupBatchSize());
        for (MediaFile file : expiring) {
            events.publishEvent(new MediaExpiringSoon(
                    UUID.randomUUID(), file.getId(), file.getOwnerUserId(), file.getPurpose(),
                    // Guarded by the query: only files with an expiry are selected.
                    java.util.Objects.requireNonNull(file.getExpiresAt()), now));
            file.markExpiryWarningSent(now);
            store.save(file);
        }
        if (!expiring.isEmpty()) {
            log.info("Announced {} file(s) expiring within {} day(s)",
                    expiring.size(), limits.expiryWarningDays());
        }
        return expiring.size();
    }

    /**
     * docs/11 §11.4: a record stuck awaiting an upload for more than a day goes, <em>and the object
     * behind it if one exists</em>.
     *
     * <p>The second half is the part that matters. An upload that started and never confirmed still
     * put bytes in the bucket, and nothing points at them — that is the leak nobody notices for a
     * year, and it is the one this job exists for.
     */
    @Transactional
    public int deleteAbandonedUploads() {
        Instant cutoff = clock.instant().minus(limits.abandonedAfter());
        List<MediaFile> abandoned = store.findAbandoned(cutoff, limits.cleanupBatchSize());
        int removed = 0;
        for (MediaFile file : abandoned) {
            if (removeQuietly(file, "abandoned")) {
                removed++;
            }
        }
        if (removed > 0) {
            log.info("Removed {} abandoned upload(s) of {} found", removed, abandoned.size());
        }
        return removed;
    }

    /**
     * Everything one person owns, for docs/21 §21.1, which lists "all the owner's files" with no
     * exception. Objects included; that is the whole point.
     *
     * <p>The row goes too, unlike every other removal here. Elsewhere a deleted file keeps its record
     * so a session can still say "video deleted" — but an erased account has no sessions left to say
     * it to, and a row keyed to {@code owner_user_id} of somebody who no longer exists is precisely
     * the leftover docs/14 §14.1 forbids. AccountDeletionIntegrationTest goes looking for it.
     */
    @Transactional
    public int deleteEverythingOwnedBy(UUID ownerUserId) {
        int removed = 0;
        for (MediaFile file : store.findLiveFilesOf(ownerUserId)) {
            if (removeQuietly(file, "owner deleted")) {
                removed++;
            }
        }
        // Tombstones from earlier removals are erased as well: they carry the same owner reference.
        store.eraseRecordsOf(ownerUserId);
        return removed;
    }

    /**
     * One file's worth of work, isolated from the rest of the batch.
     *
     * <p>An unreachable store must not stop the other four hundred files in the run. The record is
     * left exactly as it was, so the next pass tries again — which is the same property that makes
     * the job idempotent.
     */
    private boolean removeQuietly(MediaFile file, String because) {
        try {
            media.removeObjectThenRecord(file);
            return true;
        } catch (ObjectStore.ObjectStoreUnavailableException unreachable) {
            log.warn("Could not remove {} ({}); the record is unchanged and will be retried",
                    file.getId(), because, unreachable);
            return false;
        }
    }
}
