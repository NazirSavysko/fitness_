package com.fitness.coaching.internal.service;

import com.fitness.coaching.api.RelationStatus;
import com.fitness.coaching.internal.domain.CoachingRelation;
import com.fitness.coaching.internal.repository.CoachingStore;
import com.fitness.user.api.UserFacade;
import com.fitness.user.api.UserSummary;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The trainer's client list (docs/09 §9.4 step 1).
 *
 * <p>Sorted the way this module can sort it — most recently started first. docs/09 wants those with
 * something unanswered at the top, and that ordering needs unread counts and recent activity, which
 * live in {@code chat} and {@code workout} above this module. The client merges and re-sorts.
 *
 * <p>Names arrive in <strong>one</strong> call to {@code user} for the whole page. A lookup per row
 * is the classic way to turn a list of thirty clients into thirty-one queries.
 */
@Service
@RequiredArgsConstructor
public class TrainerClientService {

    private final CoachingStore store;
    private final UserFacade users;

    @Transactional(readOnly = true)
    public Page<TrainerClientView> listFor(UUID trainerId, Pageable pageable) {
        Page<CoachingRelation> relations = store.listActiveClientsOf(trainerId, pageable);
        Set<UUID> clientIds = relations.getContent().stream()
                .map(CoachingRelation::getClientUserId)
                .collect(Collectors.toSet());
        Map<UUID, UserSummary> profiles = clientIds.isEmpty() ? Map.of() : users.findUsers(clientIds);

        return relations.map(relation -> {
            UserSummary profile = profiles.get(relation.getClientUserId());
            return new TrainerClientView(
                    relation.getClientUserId(),
                    profile == null ? null : profile.displayName(),
                    profile == null ? null : profile.photoMediaId(),
                    relation.getStatus(),
                    relation.getStartedAt());
        });
    }

    /**
     * One row of the client list.
     *
     * <p>Built for this screen and nothing else. docs/02 §2.3 keeps the client's address away from
     * their trainer, and the surest way to honour that is a record with nowhere to put one.
     */
    public record TrainerClientView(
            UUID clientId,
            @Nullable String displayName,
            @Nullable UUID photoMediaId,
            RelationStatus status,
            @Nullable Instant startedAt
    ) {
    }
}
