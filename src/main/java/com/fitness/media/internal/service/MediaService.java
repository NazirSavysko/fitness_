package com.fitness.media.internal.service;

import com.fitness.media.api.MediaConfirmation;
import com.fitness.media.api.MediaFacade;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.ServiceUnavailableException;
import com.fitness.media.api.MediaFileSummary;
import com.fitness.media.api.MediaPurpose;
import com.fitness.media.api.MediaStatus;
import com.fitness.media.api.MediaUploadRequest;
import com.fitness.media.api.MediaUploadTicket;
import com.fitness.media.api.MediaViewLink;
import com.fitness.media.internal.domain.MediaFile;
import com.fitness.media.internal.repository.MediaStore;
import com.fitness.media.internal.storage.ObjectStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The implementation of {@link MediaFacade}, and the whole of what this module decides.
 *
 * <p>One authorisation rule, applied everywhere: the caller must own the file. Nothing here knows
 * about trainers, clients or relationships, and nothing here can be persuaded to — the only
 * identifier it accepts alongside a file is the owner it must match (docs/11 §11.5).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MediaService implements MediaFacade {

    private final MediaStore store;
    private final ObjectStore objects;
    private final MediaRules rules;
    private final Clock clock;

    /**
     * Steps four of docs/11 §11.4: check the limits, create the record, hand back a link.
     *
     * <p>The record is written before the link is issued. If the client never uploads, a row in
     * {@code PENDING_UPLOAD} is what the cleanup job later finds and tidies — issuing the link first
     * and recording afterwards is how an object ends up in the bucket with nothing pointing at it.
     */
    @Override
    @Transactional
    public Optional<MediaUploadTicket> requestUpload(UUID ownerUserId, MediaUploadRequest request) {
        Optional<MediaRules.Refusal> refusal = rules.refuse(request);
        if (refusal.isPresent()) {
            log.debug("Refused an upload for {}: {}", ownerUserId, refusal.get().detail());
            return Optional.empty();
        }

        Instant now = clock.instant();
        MediaFile file = store.save(MediaFile.pending(
                ownerUserId, request.purpose(), request.contentType(),
                request.sizeBytes(), request.durationSec(), now));

        Duration ttl = rules.linkTtl();
        String url = objects.presignPut(
                file.getStorageKey(), file.getContentType(), file.getSizeBytes(),
                UploadMetadata.forDuration(request.durationSec()), ttl);
        return Optional.of(new MediaUploadTicket(file.getId(), url, now.plus(ttl)));
    }

    /**
     * Step seven, and the only place a client's claims meet reality.
     *
     * <p>Order matters. Storage is asked first, because a size mismatch has to be discovered before
     * the row says {@code UPLOADED}; and a mismatch deletes the object, because the alternative is
     * paying to store a file that was refused.
     */
    @Override
    @Transactional
    public MediaConfirmation confirmUpload(UUID mediaFileId, UUID ownerUserId) {
        MediaFile file = store.findOwnedBy(mediaFileId, ownerUserId).orElse(null);
        if (file == null) {
            return rejected(MediaConfirmation.Reason.NOT_FOUND, "No such file");
        }
        return switch (file.getStatus()) {
            case UPLOADED -> new MediaConfirmation.AlreadyConfirmed(MediaMapper.toSummary(file));
            case DELETED -> rejected(
                    MediaConfirmation.Reason.ALREADY_DELETED, "This file has already been deleted");
            case PENDING_UPLOAD -> verifyAgainstStore(file);
        };
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isUploaded(UUID mediaFileId, UUID ownerUserId) {
        return store.findOwnedBy(mediaFileId, ownerUserId)
                .filter(MediaFile::uploaded)
                .isPresent();
    }

    /**
     * docs/11 §11.4: fifteen minutes, and no other kind of link exists. There is no method here that
     * returns a bucket URL, so there is nothing for a caller to accidentally persist.
     */
    @Override
    @Transactional(readOnly = true)
    public Optional<MediaViewLink> viewLink(UUID mediaFileId, UUID ownerUserId) {
        return store.findOwnedBy(mediaFileId, ownerUserId)
                .filter(MediaFile::uploaded)
                .map(file -> {
                    Duration ttl = rules.linkTtl();
                    return new MediaViewLink(
                            objects.presignGet(file.getStorageKey(), ttl), clock.instant().plus(ttl));
                });
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MediaFileSummary> find(UUID mediaFileId, UUID ownerUserId) {
        return store.findOwnedBy(mediaFileId, ownerUserId).map(MediaMapper::toSummary);
    }

    /**
     * docs/11 §11.2: the client may remove their own video at any time. The object goes, the row
     * stays — the session still has to be able to say the video is no longer there.
     */
    @Override
    @Transactional
    public void delete(UUID mediaFileId, UUID ownerUserId) {
        try {
            store.findOwnedBy(mediaFileId, ownerUserId)
                    .filter(file -> file.getStatus() != MediaStatus.DELETED)
                    .ifPresent(this::removeObjectThenRecord);
        } catch (ObjectStore.ObjectStoreUnavailableException unreachable) {
            // A person pressing delete deserves "try again", not an internal error. The record is
            // untouched, so the retention job will finish the job if they do not come back.
            throw new ServiceUnavailableException(
                    ErrorCode.MEDIA_STORAGE_UNAVAILABLE,
                    "File storage is not reachable; the file was not removed");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public long countUploadedSince(UUID ownerUserId, MediaPurpose purpose, Instant since) {
        return store.countUploadedSince(ownerUserId, purpose, since);
    }

    /**
     * docs/13 §13.1: what is currently stored. Only {@code UPLOADED} rows count — a deleted file's
     * record survives so a session can say "video deleted", and counting it would show an
     * administrator storage nobody is paying for.
     */
    @Override
    @Transactional(readOnly = true)
    public com.fitness.media.api.StorageTotals storageTotals() {
        return store.storageTotals();
    }

    /**
     * Deletes the object first and the record second (docs/11 §11.3, and the same order the jobs use).
     *
     * <p>The order is the whole point. Object first means a failure leaves a stored object with a row
     * still pointing at it — visible, findable, and retried on the next run. Row first means a
     * successful-looking delete that quietly keeps paying for a file nobody can name.
     */
    void removeObjectThenRecord(MediaFile file) {
        objects.delete(file.getStorageKey());
        file.markDeleted(clock.instant());
        store.save(file);
    }

    private MediaConfirmation verifyAgainstStore(MediaFile file) {
        Optional<ObjectStore.StoredObject> stored;
        try {
            stored = objects.head(file.getStorageKey());
        } catch (ObjectStore.ObjectStoreUnavailableException unreachable) {
            // Nothing is decided. The record stays PENDING_UPLOAD and the client may try again;
            // if it never does, the abandoned-upload job tidies it after a day.
            log.warn("Could not reach storage while confirming {}", file.getId(), unreachable);
            return rejected(
                    MediaConfirmation.Reason.STORAGE_UNAVAILABLE, "Storage could not be reached");
        }
        if (stored.isEmpty()) {
            return rejected(MediaConfirmation.Reason.OBJECT_MISSING, "Nothing was uploaded");
        }

        ObjectStore.StoredObject object = stored.get();
        if (object.sizeBytes() != file.getSizeBytes()) {
            log.info("Refused {}: declared {} bytes, stored {} bytes",
                    file.getId(), file.getSizeBytes(), object.sizeBytes());
            return discard(file, MediaConfirmation.Reason.SIZE_MISMATCH,
                    "The uploaded file is not the size that was declared");
        }

        Integer duration = null;
        if (file.getPurpose().isVideo()) {
            Optional<Integer> verified = UploadMetadata.durationOf(object.metadata());
            if (verified.isEmpty() || verified.get() > rules.maxDurationSec()) {
                return discard(file, MediaConfirmation.Reason.DURATION_UNVERIFIED,
                        "The length of the uploaded video could not be established within the allowance");
            }
            duration = verified.get();
        }

        file.confirmUploaded(
                object.sizeBytes(), duration, rules.retentionFor(file.getPurpose()), clock.instant());
        store.save(file);
        return new MediaConfirmation.Confirmed(MediaMapper.toSummary(file));
    }

    /**
     * A refused upload must not stay in the bucket. If the object cannot be removed right now the
     * refusal still stands and the abandoned-upload job will find it — the client is never told a
     * file was accepted because tidying up failed.
     */
    private MediaConfirmation discard(
            MediaFile file, MediaConfirmation.Reason reason, String detail) {
        try {
            objects.delete(file.getStorageKey());
            file.markDeleted(clock.instant());
            store.save(file);
        } catch (ObjectStore.ObjectStoreUnavailableException unreachable) {
            log.warn("Refused {} but could not remove the object; cleanup will retry",
                    file.getId(), unreachable);
        }
        return rejected(reason, detail);
    }

    private static MediaConfirmation rejected(MediaConfirmation.Reason reason, String detail) {
        return new MediaConfirmation.Rejected(reason, detail);
    }
}
