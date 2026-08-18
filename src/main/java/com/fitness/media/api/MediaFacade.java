package com.fitness.media.api;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Everything another module may ask of {@code media}.
 *
 * <p>Every method takes an owner and checks it. There is no method that answers "who owns this" and
 * none that grants access on any other basis, because this module has no other basis to offer —
 * docs/11 §11.5 puts contextual permission in the module that holds the context.
 *
 * <p>The modules above adapt this to their own narrow ports rather than calling it everywhere, the
 * same way they treat {@code CoachingFacade}. So {@code workout} asks about videos,
 * {@code chat} about images, {@code user} about profile photographs, and none of them can
 * accidentally reach a capability they had no business having.
 */
public interface MediaFacade {

    /**
     * A record in {@code PENDING_UPLOAD} and a pre-signed PUT link for it.
     *
     * <p>Empty when the file is refused: wrong content type for the purpose, over the size limit, or
     * over the duration limit. The declared size and duration are signed into the link, so the
     * client cannot upload something other than what it asked permission for.
     */
    Optional<MediaUploadTicket> requestUpload(UUID ownerUserId, MediaUploadRequest request);

    /**
     * Step seven of docs/11 §11.4, and the only place the client's claims are checked against
     * reality: the object has to exist, and its real size and duration have to match what was
     * declared. A mismatch deletes the object and refuses.
     */
    MediaConfirmation confirmUpload(UUID mediaFileId, UUID ownerUserId);

    /** True only for a file that is {@code UPLOADED} and owned by this person. */
    boolean isUploaded(UUID mediaFileId, UUID ownerUserId);

    /**
     * A pre-signed GET link, valid for fifteen minutes.
     *
     * <p>Empty when the file is not this person's, is not uploaded, or has been deleted. Never a
     * permanent URL: a leaked permanent link is a leaked video for as long as the object exists.
     */
    Optional<MediaViewLink> viewLink(UUID mediaFileId, UUID ownerUserId);

    Optional<MediaFileSummary> find(UUID mediaFileId, UUID ownerUserId);

    /** Deletes the object and marks the record. Silent when there is nothing of this person to delete. */
    void delete(UUID mediaFileId, UUID ownerUserId);

    /**
     * How many files of this purpose this person has had accepted since an instant.
     *
     * <p>docs/11 §11.3 caps videos per month, and the cap exists because storage costs money — so it
     * is counted where the storage is, not where the sets are. A count taken from another module's
     * rows would drift from what is actually billed.
     */
    long countUploadedSince(UUID ownerUserId, MediaPurpose purpose, Instant since);

    /**
     * What is currently stored, across everybody (docs/13 §13.1).
     *
     * <p>Two numbers. This is the one part of the product that costs real money, so an administrator
     * needs the total — and needs nothing else, which is why nothing else is here.
     */
    StorageTotals storageTotals();
}
