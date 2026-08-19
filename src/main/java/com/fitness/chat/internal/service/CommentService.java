package com.fitness.chat.internal.service;

import com.fitness.auth.api.CurrentUser;
import com.fitness.chat.api.event.VideoCommented;
import com.fitness.chat.api.event.WorkoutCommented;
import com.fitness.chat.internal.domain.VideoComment;
import com.fitness.chat.internal.domain.WorkoutComment;
import com.fitness.chat.internal.repository.ChatStore;
import com.fitness.chat.spi.WorkoutSessionPort;
import com.fitness.configuration.properties.ChatProperties;
import com.fitness.user.api.UserSummary;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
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
 * The trainer's comments on sessions and videos (docs/10 §10.1).
 *
 * <p>They live here rather than in {@code workout} because a comment is communication, and
 * {@code workout} owns facts. The session is a foreign identifier and nothing more; whose session it
 * is comes from {@link WorkoutSessionPort}, never from a query into another module's tables.
 *
 * <p>Only a trainer may write one. The client already has notes on their own session (docs/07 §7.4)
 * — a client commenting on themselves would be two features doing the same thing badly.
 */
@Service
@RequiredArgsConstructor
public class CommentService {

    private final ChatStore store;
    private final ChatAccess access;
    private final ChatDirectory directory;
    private final WorkoutSessionPort workouts;
    private final ChatProperties limits;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Transactional
    public ChatViews.Comment commentOnWorkout(UUID workoutId, String body) {
        CurrentUser trainer = access.requireVerifiedUser();
        UUID clientId = workouts.ownerOfSession(workoutId).orElseThrow(ChatErrors::commentNotFound);
        requireActiveTrainerOf(trainer.userId(), clientId);
        requireWithinLimit(body);

        WorkoutComment comment = store.save(
                new WorkoutComment(workoutId, clientId, trainer.userId(), body, clock.instant()));
        events.publishEvent(new WorkoutCommented(
                UUID.randomUUID(), comment.getId(), workoutId, trainer.userId(), clientId,
                clock.instant()));
        return ChatMapper.toComment(comment, nameOf(trainer.userId()));
    }

    /**
     * docs/09 §9.3 takes the trainer's access away when the collaboration ends, but not the client's:
     * the advice was written for them and stays with them.
     */
    @Transactional(readOnly = true)
    public List<ChatViews.Comment> commentsOnWorkout(UUID workoutId) {
        CurrentUser reader = access.requireVerifiedUser();
        UUID clientId = workouts.ownerOfSession(workoutId).orElseThrow(ChatErrors::commentNotFound);
        requireMayReadAbout(reader.userId(), clientId);

        List<WorkoutComment> comments = store.commentsOnSession(workoutId);
        Map<UUID, UserSummary> trainers = namesOf(comments.stream()
                .map(WorkoutComment::getTrainerUserId).toList());
        List<ChatViews.Comment> views = new ArrayList<>(comments.size());
        comments.forEach(comment ->
                views.add(ChatMapper.toComment(comment, trainers.get(comment.getTrainerUserId()))));
        return List.copyOf(views);
    }

    @Transactional
    public void deleteWorkoutComment(UUID commentId) {
        CurrentUser trainer = access.requireVerifiedUser();
        WorkoutComment comment = store.findWorkoutComment(commentId)
                .orElseThrow(ChatErrors::commentNotFound);
        if (!comment.writtenBy(trainer.userId())) {
            throw ChatErrors.commentNotFound();
        }
        requireActiveTrainerOf(trainer.userId(), comment.getClientUserId());
        comment.softDelete();
        store.save(comment);
    }

    @Transactional
    public ChatViews.Comment commentOnVideo(UUID videoId, String body) {
        CurrentUser trainer = access.requireVerifiedUser();
        UUID clientId = workouts.ownerOfVideo(videoId).orElseThrow(ChatErrors::commentNotFound);
        requireActiveTrainerOf(trainer.userId(), clientId);
        requireWithinLimit(body);

        VideoComment comment = store.save(
                new VideoComment(videoId, clientId, trainer.userId(), body, clock.instant()));
        events.publishEvent(new VideoCommented(
                UUID.randomUUID(), comment.getId(), videoId, trainer.userId(), clientId,
                clock.instant()));
        return ChatMapper.toComment(comment, nameOf(trainer.userId()));
    }

    @Transactional(readOnly = true)
    public List<ChatViews.Comment> commentsOnVideo(UUID videoId) {
        CurrentUser reader = access.requireVerifiedUser();
        UUID clientId = workouts.ownerOfVideo(videoId).orElseThrow(ChatErrors::commentNotFound);
        requireMayReadAbout(reader.userId(), clientId);

        List<VideoComment> comments = store.commentsOnVideo(videoId);
        Map<UUID, UserSummary> trainers = namesOf(comments.stream()
                .map(VideoComment::getTrainerUserId).toList());
        List<ChatViews.Comment> views = new ArrayList<>(comments.size());
        comments.forEach(comment ->
                views.add(ChatMapper.toComment(comment, trainers.get(comment.getTrainerUserId()))));
        return List.copyOf(views);
    }

    /**
     * The "commented / not commented" marker prompt 49 specified and could not build: {@code workout}
     * must not depend on {@code chat} for a badge. So the flag comes from here and the client asks
     * for it with the identifiers it is already showing.
     *
     * <p>Identifiers the caller has no business seeing are dropped without a word, for the same
     * reason as everywhere else — a per-identifier error is a way of testing which ones exist.
     */
    @Transactional(readOnly = true)
    public List<ChatViews.CommentCount> commentCounts(Collection<UUID> workoutIds) {
        CurrentUser reader = access.requireVerifiedUser();
        if (workoutIds.size() > limits.commentCountsPerRequest()) {
            throw ChatErrors.validation(
                    "At most " + limits.commentCountsPerRequest() + " sessions may be asked about at once");
        }

        Set<UUID> distinct = new LinkedHashSet<>(workoutIds);
        Map<UUID, UUID> owners = workouts.ownersOfSessions(distinct);
        List<UUID> visible = distinct.stream()
                .filter(workoutId -> mayReadAbout(reader.userId(), owners.get(workoutId)))
                .toList();

        Map<UUID, Integer> counts = store.commentCounts(visible);
        List<ChatViews.CommentCount> answer = new ArrayList<>(visible.size());
        visible.forEach(workoutId ->
                answer.add(new ChatViews.CommentCount(workoutId, counts.getOrDefault(workoutId, 0))));
        return List.copyOf(answer);
    }

    /** docs/21 §21.1: a deleted account's writing goes, and the row stays so history keeps its shape. */
    @Transactional
    public void eraseCommentsBy(UUID trainerUserId) {
        store.workoutCommentsBy(trainerUserId).forEach(comment -> {
            comment.softDelete();
            store.save(comment);
        });
        store.videoCommentsBy(trainerUserId).forEach(comment -> {
            comment.softDelete();
            store.save(comment);
        });
    }

    private void requireActiveTrainerOf(UUID callerId, UUID clientId) {
        if (callerId.equals(clientId) || !access.isActiveTrainerOf(callerId, clientId)) {
            throw ChatErrors.trainerOnlyComment();
        }
    }

    private void requireMayReadAbout(UUID readerId, UUID clientId) {
        if (!mayReadAbout(readerId, clientId)) {
            throw ChatErrors.commentNotFound();
        }
    }

    private boolean mayReadAbout(UUID readerId, @Nullable UUID clientId) {
        if (clientId == null) {
            return false;
        }
        return readerId.equals(clientId) || access.hasLiveRelation(readerId, clientId);
    }

    private void requireWithinLimit(String body) {
        if (body.strip().length() > limits.commentMaxLength()) {
            throw ChatErrors.validation(
                    "A comment may be at most " + limits.commentMaxLength() + " characters");
        }
    }

    private @Nullable UserSummary nameOf(UUID userId) {
        return directory.namesOf(Set.of(userId)).get(userId);
    }

    private Map<UUID, UserSummary> namesOf(Collection<UUID> userIds) {
        return directory.namesOf(userIds);
    }
}
