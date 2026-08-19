package com.fitness.chat.internal.service;

import com.fitness.auth.api.CurrentUser;
import com.fitness.chat.internal.repository.ChatStore;
import com.fitness.chat.spi.MediaPort;
import com.fitness.configuration.properties.MediaProperties;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Images on messages, following the three steps of docs/11 §11.4: ask for a link, push the bytes
 * straight to storage, confirm.
 *
 * <p>This module checks that the caller is in the conversation and then asks {@code media} for a
 * link. {@code media} never learns what a conversation is — the module that knows the context does
 * the contextual check, which is what keeps the dependency graph from closing into a loop
 * (docs/20 §20.2).
 *
 * <p>Unlike a video, an image needs no active trainer: docs/11 §11.4 says the relationship check is
 * the video path's, and by the time anybody is in a conversation the pair already exists.
 */
@Service
@RequiredArgsConstructor
public class AttachmentService {

    private final ChatStore store;
    private final ChatAccess access;
    private final MediaPort media;
    private final MediaProperties mediaLimits;

    @Transactional(readOnly = true)
    public ChatViews.UploadTicket requestUpload(UUID conversationId, String contentType, long sizeBytes) {
        CurrentUser sender = access.requireVerifiedUser();
        access.requireWritable(
                store.findConversation(conversationId).orElseThrow(ChatErrors::conversationNotFound),
                sender.userId());

        if (sizeBytes > mediaLimits.imageMaxSizeBytes()) {
            throw ChatErrors.validation(
                    "An image may be at most " + mediaLimits.imageMaxSizeMb() + " MB");
        }
        return media.requestImageUpload(
                        sender.userId(), new MediaPort.ImageUploadRequest(contentType, sizeBytes))
                .map(ticket -> new ChatViews.UploadTicket(
                        ticket.mediaFileId(), ticket.uploadUrl(), ticket.expiresAt()))
                .orElseThrow(ChatErrors::attachmentUnavailable);
    }

    /**
     * Step three. Until this succeeds the file is not attachable — {@code MessageService} asks
     * storage whether it arrived and refuses the message if it did not, so a conversation never
     * shows a picture that does not exist.
     */
    @Transactional(readOnly = true)
    public void confirmUpload(UUID conversationId, UUID mediaFileId) {
        CurrentUser sender = access.requireVerifiedUser();
        access.requireWritable(
                store.findConversation(conversationId).orElseThrow(ChatErrors::conversationNotFound),
                sender.userId());
        if (!media.markUploaded(mediaFileId, sender.userId())) {
            throw ChatErrors.attachmentNotConfirmed();
        }
    }
}
