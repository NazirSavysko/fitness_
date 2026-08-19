package com.fitness.chat.internal.service;

import com.fitness.chat.spi.MediaPort;
import com.fitness.media.api.MediaConfirmation;
import com.fitness.media.api.MediaFacade;
import com.fitness.media.api.MediaPurpose;
import com.fitness.media.api.MediaUploadRequest;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * The real answer to what {@code chat} has been asking a stand-in until now.
 *
 * <p>Delegation only. docs/11 §11.4 says an image needs no relationship check — this module has
 * already established that the caller is in the conversation before it gets here, and {@code media}
 * checks the one thing it can: that the file belongs to the person claiming it.
 */
@Slf4j
// Named explicitly: workout declares an adapter with the same simple name (docs/31 decision 60).
@Component("chatMediaAdapter")
@RequiredArgsConstructor
public class MediaAdapter implements MediaPort {

    private final MediaFacade media;

    @Override
    public Optional<MediaUploadTicket> requestImageUpload(
            UUID ownerUserId, ImageUploadRequest request) {
        return media.requestUpload(
                        ownerUserId,
                        MediaUploadRequest.image(
                                MediaPurpose.MESSAGE_IMAGE, request.contentType(), request.sizeBytes()))
                .map(ticket -> new MediaUploadTicket(
                        ticket.mediaFileId(), ticket.uploadUrl(), ticket.expiresAt()));
    }

    @Override
    public boolean markUploaded(UUID mediaFileId, UUID ownerUserId) {
        MediaConfirmation confirmation = media.confirmUpload(mediaFileId, ownerUserId);
        return switch (confirmation) {
            case MediaConfirmation.Confirmed ignored -> true;
            case MediaConfirmation.AlreadyConfirmed ignored -> true;
            case MediaConfirmation.Rejected rejected -> {
                log.info("Storage refused image {}: {} — {}",
                        mediaFileId, rejected.reason(), rejected.detail());
                yield false;
            }
        };
    }

    @Override
    public boolean isUploaded(UUID mediaFileId, UUID ownerUserId) {
        return media.isUploaded(mediaFileId, ownerUserId);
    }

    @Override
    public void delete(UUID mediaFileId, UUID ownerUserId) {
        media.delete(mediaFileId, ownerUserId);
    }
}
