package com.fitness.chat.internal.service;

import com.fitness.chat.internal.domain.ReferenceType;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * What it takes to send a message.
 *
 * <p>Note what is absent: a recipient. docs/31 item 37 has no way to find a person and write to
 * them, so the only thing a sender names is a conversation that already exists — and conversations
 * are created by {@code coaching}, not by anybody wanting to talk.
 */
public record SendMessageCommand(
        UUID conversationId,
        String body,
        @Nullable UUID replyToMessageId,
        ReferenceType refType,
        @Nullable UUID refId,
        List<UUID> attachmentMediaIds
) {

    public SendMessageCommand {
        Objects.requireNonNull(conversationId, "conversationId");
        Objects.requireNonNull(body, "body");
        Objects.requireNonNull(refType, "refType");
        attachmentMediaIds = List.copyOf(attachmentMediaIds);
    }
}
