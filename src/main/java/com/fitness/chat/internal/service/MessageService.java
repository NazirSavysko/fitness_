package com.fitness.chat.internal.service;

import com.fitness.auth.api.CurrentUser;
import com.fitness.chat.api.event.MessageSent;
import com.fitness.chat.internal.domain.ChatLimits;
import com.fitness.chat.internal.domain.Conversation;
import com.fitness.chat.internal.domain.Message;
import com.fitness.chat.internal.domain.MessageRead;
import com.fitness.chat.internal.repository.ChatStore;
import com.fitness.chat.spi.MediaPort;
import com.fitness.configuration.properties.ChatProperties;
import com.fitness.user.api.UserSummary;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sending, reading and deleting messages.
 *
 * <p>Delivery is polling (docs/10 §10.3), and that is an internal detail: this class offers
 * "messages after this one" and "send this", which is the whole contract §10.3 asks be kept stable
 * so a persistent connection could replace the polling without touching anything else.
 */
@Service
@RequiredArgsConstructor
public class MessageService {

    private final ChatStore store;
    private final ChatAccess access;
    private final ChatDirectory directory;
    private final ReferenceResolver references;
    private final SendRateLimiter rateLimiter;
    private final MediaPort media;
    private final ChatProperties limits;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Transactional
    public ChatViews.Message send(SendMessageCommand command) {
        CurrentUser sender = access.requireVerifiedUser();
        Conversation conversation = access.requireWritable(
                store.findConversation(command.conversationId()).orElseThrow(ChatErrors::conversationNotFound),
                sender.userId());

        rateLimiter.recordSend(sender.userId());
        requireBodyWithinLimit(command.body());
        references.validate(command.refType(), command.refId(), participants(conversation));
        requireAttachmentsConfirmed(sender.userId(), command.attachmentMediaIds());

        Message message = Message.send(
                conversation, sender.userId(), command.body(), replyTarget(conversation, command),
                command.refType(), command.refId(), command.attachmentMediaIds(), clock.instant());
        store.save(message);
        store.save(conversation);

        events.publishEvent(new MessageSent(
                UUID.randomUUID(), conversation.getId(), message.getId(), sender.userId(),
                conversation.counterpartOf(sender.userId()), clock.instant()));
        return render(List.of(message)).getFirst();
    }

    /**
     * A page of messages.
     *
     * <p>{@code after} walks forwards and returns oldest first; anything else walks backwards from
     * the newest and returns newest first. The two orders are not a style choice — a page capped at
     * fifty can only be resumed without a gap in the direction it was read, and polling reads
     * forwards.
     */
    @Transactional(readOnly = true)
    public ChatViews.MessagePage messages(
            UUID conversationId, @Nullable UUID after, @Nullable UUID before, @Nullable Integer limit) {
        CurrentUser reader = access.requireVerifiedUser();
        Conversation conversation = access.requireReadable(
                store.findConversation(conversationId).orElseThrow(ChatErrors::conversationNotFound),
                reader.userId());

        int size = pageSize(limit);
        List<Message> page = after != null
                ? store.messagesAfter(conversation.getId(), cursor(conversation, after), size + 1)
                : before != null
                        ? store.messagesBefore(conversation.getId(), cursor(conversation, before), size + 1)
                        : store.newestMessages(conversation.getId(), size + 1);

        boolean hasMore = page.size() > size;
        List<Message> visible = hasMore ? page.subList(0, size) : page;
        return new ChatViews.MessagePage(
                render(visible),
                visible.isEmpty() ? null : visible.getLast().getId(),
                hasMore);
    }

    /** docs/10 §10.2: your own message, and the mark that it was here stays behind. */
    @Transactional
    public void delete(UUID messageId) {
        CurrentUser user = access.requireVerifiedUser();
        Message message = store.findMessage(messageId).orElseThrow(ChatErrors::messageNotFound);
        access.requireReadable(message.getConversation(), user.userId());
        if (!message.sentBy(user.userId())) {
            throw ChatErrors.notYourMessage();
        }
        List<UUID> orphaned = message.mediaFileIds();
        message.softDelete();
        store.save(message);
        orphaned.forEach(mediaFileId -> media.delete(mediaFileId, user.userId()));
    }

    /** Moves this participant's read pointer, from which every unread count is derived. */
    @Transactional
    public void markRead(UUID conversationId, UUID lastReadMessageId) {
        CurrentUser reader = access.requireVerifiedUser();
        Conversation conversation = access.requireReadable(
                store.findConversation(conversationId).orElseThrow(ChatErrors::conversationNotFound),
                reader.userId());
        Message message = store.findMessage(lastReadMessageId).orElseThrow(ChatErrors::messageNotFound);
        if (!message.getConversation().getId().equals(conversation.getId())) {
            throw ChatErrors.messageNotFound();
        }

        store.findReadPointer(conversation.getId(), reader.userId())
                .ifPresentOrElse(
                        pointer -> pointer.markRead(message, clock.instant()),
                        () -> store.save(new MessageRead(
                                conversation.getId(), reader.userId(), message, clock.instant())));
    }

    /** One bulk name lookup and one reference lookup for the whole page, never one per message. */
    private List<ChatViews.Message> render(List<Message> messages) {
        Set<UUID> senderIds = new LinkedHashSet<>();
        messages.forEach(message -> senderIds.add(message.getSenderUserId()));
        Map<UUID, UserSummary> senders = directory.namesOf(senderIds);
        Map<UUID, ChatViews.Reference> resolved =
                references.describe(ChatMapper.referencedTargets(messages));

        List<ChatViews.Message> rendered = new ArrayList<>(messages.size());
        messages.forEach(message -> rendered.add(ChatMapper.toMessage(message, senders, resolved)));
        return rendered;
    }

    /**
     * The cursor is a message identifier, resolved here to the {@code (createdAt, id)} pair the
     * ordering is built on. An offset would shift under every insert; this pair is unique, never
     * changes, and survives the message being deleted, because a tombstone keeps its place.
     */
    private Message cursor(Conversation conversation, UUID messageId) {
        Message message = store.findMessage(messageId).orElseThrow(ChatErrors::messageNotFound);
        if (!message.getConversation().getId().equals(conversation.getId())) {
            throw ChatErrors.messageNotFound();
        }
        return message;
    }

    private @Nullable UUID replyTarget(Conversation conversation, SendMessageCommand command) {
        UUID replyTo = command.replyToMessageId();
        if (replyTo == null) {
            return null;
        }
        return cursor(conversation, replyTo).getId();
    }

    /**
     * Every image must have finished uploading. A message pointing at a file that never arrived
     * would render as a broken frame in somebody else's conversation, permanently.
     */
    private void requireAttachmentsConfirmed(UUID senderId, List<UUID> mediaFileIds) {
        if (mediaFileIds.size() > limits.attachmentsPerMessage()) {
            throw ChatErrors.validation(
                    "A message may carry at most " + limits.attachmentsPerMessage() + " images");
        }
        for (UUID mediaFileId : mediaFileIds) {
            if (!media.isUploaded(mediaFileId, senderId)) {
                throw ChatErrors.attachmentNotConfirmed();
            }
        }
    }

    private void requireBodyWithinLimit(String body) {
        if (body.strip().length() > limits.messageMaxLength()) {
            throw ChatErrors.validation(
                    "A message may be at most " + limits.messageMaxLength() + " characters");
        }
    }

    private static Set<UUID> participants(Conversation conversation) {
        return Set.of(conversation.getTrainerUserId(), conversation.getClientUserId());
    }

    private int pageSize(@Nullable Integer requested) {
        int configured = Math.min(limits.pageSize(), ChatLimits.MAX_PAGE_SIZE);
        return requested == null ? configured : Math.max(1, Math.min(requested, configured));
    }
}
