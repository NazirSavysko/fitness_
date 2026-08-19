package com.fitness.chat.web;

import com.fitness.chat.internal.service.AttachmentService;
import com.fitness.chat.internal.service.ChatViews;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The two ends of docs/11 §11.4 for images: ask for a link, and say when the upload finished. The
 * bytes never pass through this application.
 */
@RestController
@RequestMapping("/api/{version}/conversations/{conversationId}/attachments")
@PreAuthorize("@chatWebAccess.emailVerified()")
@RequiredArgsConstructor
public class AttachmentController {

    private final AttachmentService attachments;

    @PostMapping(version = "1")
    public ChatViews.UploadTicket requestUpload(
            @PathVariable UUID conversationId,
            @Valid @RequestBody ChatDtos.UploadRequest request) {
        return attachments.requestUpload(conversationId, request.contentType(), request.sizeBytes());
    }

    @PostMapping(path = "/{mediaFileId}/confirm", version = "1")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmUpload(
            @PathVariable UUID conversationId, @PathVariable UUID mediaFileId) {
        attachments.confirmUpload(conversationId, mediaFileId);
    }
}
