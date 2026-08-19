package com.fitness.workout.internal.service;

import com.fitness.media.api.MediaConfirmation;
import com.fitness.media.api.MediaFacade;
import com.fitness.media.api.MediaPurpose;
import com.fitness.media.api.MediaUploadRequest;
import com.fitness.workout.spi.MediaPort;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * The real answer to what {@code workout} has been asking a stand-in until now.
 *
 * <p>It delegates and nothing more. The dependency runs downwards — {@code workout} is level 7 and
 * {@code media} is level 1 — and the narrow port stays in place so this module can only reach the
 * handful of file operations a video needs, rather than the whole of {@code media}.
 *
 * <p>Note what this adapter does <em>not</em> pass on: the relationship. docs/11 §11.5 has the trainer
 * check happen in {@link WorkoutAccessRules} before anything here is called, and {@code media} never
 * learns that trainers exist.
 */
@Slf4j
@Component("workoutMediaAdapter")
@RequiredArgsConstructor
public class MediaAdapter implements MediaPort {

    private final MediaFacade media;

    @Override
    public Optional<MediaUploadTicket> requestVideoUpload(
            UUID ownerUserId, VideoUploadRequest request) {
        return media.requestUpload(
                        ownerUserId,
                        MediaUploadRequest.video(
                                request.contentType(), request.sizeBytes(), request.durationSec()))
                .map(ticket -> new MediaUploadTicket(
                        ticket.mediaFileId(), ticket.uploadUrl(), ticket.expiresAt()));
    }

    /**
     * Storage has the last word. A confirmation that {@code media} refused — wrong size, unverifiable
     * length, nothing uploaded at all — is a no here, and the caller turns it into a message.
     */
    @Override
    public boolean markUploaded(UUID mediaFileId, UUID ownerUserId) {
        MediaConfirmation confirmation = media.confirmUpload(mediaFileId, ownerUserId);
        return switch (confirmation) {
            case MediaConfirmation.Confirmed ignored -> true;
            case MediaConfirmation.AlreadyConfirmed ignored -> true;
            case MediaConfirmation.Rejected rejected -> {
                log.info("Storage refused video {}: {} — {}",
                        mediaFileId, rejected.reason(), rejected.detail());
                yield false;
            }
        };
    }

    @Override
    public Optional<MediaViewLink> viewLink(UUID mediaFileId, UUID ownerUserId) {
        return media.viewLink(mediaFileId, ownerUserId)
                .map(link -> new MediaViewLink(link.url(), link.expiresAt()));
    }

    /**
     * docs/11 §11.3: the monthly allowance is counted where the storage is. Counting this module's
     * own rows instead would drift from what is actually billed the first time a set is rewritten.
     */
    @Override
    public long countVideosSince(UUID ownerUserId, Instant since) {
        return media.countUploadedSince(ownerUserId, MediaPurpose.WORKOUT_VIDEO, since);
    }

    @Override
    public void delete(UUID mediaFileId, UUID ownerUserId) {
        media.delete(mediaFileId, ownerUserId);
    }
}
