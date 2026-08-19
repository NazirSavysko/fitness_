package com.fitness.chat.web;

import com.fitness.chat.internal.domain.ReferenceType;
import com.fitness.shared.validation.NoDuplicateIds;
import com.fitness.shared.validation.SafeRichText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Every request and response body of the module.
 *
 * <p>Worth reading for what is <em>not</em> here: no request carries a recipient. docs/31 item 37
 * has no way to find a person and write to them, and the shape of the API is where that is
 * guaranteed — you address a conversation, and conversations are made by {@code coaching}.
 */
public final class ChatDtos {

    private ChatDtos() {
    }

    /**
     * {@code refType} defaults to {@code NONE}. A reference of any other kind needs a target, which
     * the aggregate checks; the transport only checks shape.
     */
    public record SendMessageRequest(
            @NotNull @NotBlank @SafeRichText(max = 4000) String body,
            @Nullable UUID replyToMessageId,
            @Nullable ReferenceType refType,
            @Nullable UUID refId,
            @Nullable @Size(max = 5) @NoDuplicateIds List<@NotNull UUID> attachmentMediaIds
    ) {

        public ReferenceType referenceType() {
            return refType == null ? ReferenceType.NONE : refType;
        }

        public List<UUID> attachments() {
            return attachmentMediaIds == null ? List.of() : List.copyOf(attachmentMediaIds);
        }
    }

    public record MarkReadRequest(@NotNull UUID lastReadMessageId) {
    }

    public record CommentRequest(
            @NotNull @NotBlank @SafeRichText(max = 2000) String body) {
    }

    /** docs/09 §9.4 wanted this marker and prompt 49 could not fill it in; this is where it comes from. */
    public record CommentCountsRequest(
            @NotNull @Size(min = 1, max = 200) @NoDuplicateIds List<@NotNull UUID> workoutIds) {
    }

    public record UploadRequest(
            @NotNull @NotBlank @Size(max = 255) String contentType,
            @NotNull @Positive Long sizeBytes) {
    }
}
