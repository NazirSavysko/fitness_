package com.fitness.chat.web;

import com.fitness.chat.internal.service.ChatViews;
import com.fitness.chat.internal.service.ConversationService;
import com.fitness.chat.internal.service.MessageService;
import com.fitness.chat.internal.service.SendMessageCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * <pre>
 * GET    /api/v1/conversations                      the ones this person is party to
 * GET    /api/v1/conversations/unread               the polled counter — one query, whatever the size
 * GET    /api/v1/conversations/{id}
 * GET    /api/v1/conversations/{id}/messages        ?after= | ?before= | neither
 * POST   /api/v1/conversations/{id}/messages
 * POST   /api/v1/conversations/{id}/read
 * POST   /api/v1/conversations/{id}/attachments
 * POST   /api/v1/conversations/{id}/attachments/{mediaFileId}/confirm
 * DELETE /api/v1/messages/{messageId}
 * </pre>
 *
 * <p>There is no endpoint to create a conversation and none that accepts a recipient. docs/31 item
 * 37: a conversation exists because {@code coaching} says a pair exists, and for no other reason.
 * There is no editing endpoint either — docs/10 §10.2 allows deleting your own message and nothing
 * else, so the absence is the feature.
 *
 * <p>{@code /unread} sits above {@code /{conversationId}} on purpose: a literal path segment must be
 * declared before the pattern that would otherwise swallow it.
 */
@RestController
@RequestMapping("/api/{version}")
@PreAuthorize("@chatWebAccess.emailVerified()")
@RequiredArgsConstructor
public class ConversationController {

    private final ConversationService conversations;
    private final MessageService messages;

    @GetMapping(path = "/conversations", version = "1")
    public List<ChatViews.Conversation> list() {
        return conversations.myConversations();
    }

    /**
     * Polled every sixty seconds by every signed-in client, open chat or not (docs/10 §10.3). It
     * answers only conversations with something unread, which for most people most of the time is
     * an empty array.
     */
    @GetMapping(path = "/conversations/unread", version = "1")
    public List<ChatViews.Unread> unread() {
        return conversations.unread();
    }

    @GetMapping(path = "/conversations/{conversationId}", version = "1")
    public ChatViews.Conversation get(@PathVariable UUID conversationId) {
        return conversations.get(conversationId);
    }

    /**
     * {@code after} is the polling direction and returns oldest first; {@code before} pages back
     * through history and returns newest first. Both are message identifiers, opaque to the client,
     * which only has to hand back the cursor it was given.
     */
    @GetMapping(path = "/conversations/{conversationId}/messages", version = "1")
    public ChatViews.MessagePage messages(
            @PathVariable UUID conversationId,
            @RequestParam(required = false) @Nullable UUID after,
            @RequestParam(required = false) @Nullable UUID before,
            @RequestParam(required = false) @Min(1) @Max(50) @Nullable Integer limit) {
        return messages.messages(conversationId, after, before, limit);
    }

    @PostMapping(path = "/conversations/{conversationId}/messages", version = "1")
    @ResponseStatus(HttpStatus.CREATED)
    public ChatViews.Message send(
            @PathVariable UUID conversationId,
            @Valid @RequestBody ChatDtos.SendMessageRequest request) {
        return messages.send(new SendMessageCommand(
                conversationId, request.body(), request.replyToMessageId(),
                request.referenceType(), request.refId(), request.attachments()));
    }

    @PostMapping(path = "/conversations/{conversationId}/read", version = "1")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(
            @PathVariable UUID conversationId,
            @Valid @RequestBody ChatDtos.MarkReadRequest request) {
        messages.markRead(conversationId, request.lastReadMessageId());
    }

    @DeleteMapping(path = "/messages/{messageId}", version = "1")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID messageId) {
        messages.delete(messageId);
    }
}
