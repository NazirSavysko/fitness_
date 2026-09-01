package com.fitness.coaching.web;

import com.fitness.coaching.api.RequestedBy;
import com.fitness.coaching.api.RelationStatus;
import com.fitness.coaching.internal.domain.CoachingRelation;
import com.fitness.shared.validation.SafeRichText;
import com.fitness.shared.web.PageResponse;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;

/** Request and response bodies. No entity crosses this boundary. */
public final class CoachingDtos {

    private CoachingDtos() {
    }

    public record RequestTrainerRequest(
            @NotNull UUID trainerId,
            @Nullable @SafeRichText(max = 1000) String message) {
    }

    public record InviteClientRequest(
            @NotNull UUID clientId,
            @Nullable @SafeRichText(max = 1000) String message) {
    }

    public record TerminateRequest(@Nullable @SafeRichText(max = 1000) String reason) {
    }

    public record RelationResponse(
            UUID id,
            UUID trainerUserId,
            UUID clientUserId,
            RelationStatus status,
            RequestedBy requestedBy,
            @Nullable String requestMessage,
            Instant createdAt,
            @Nullable Instant startedAt,
            @Nullable Instant endedAt,
            @Nullable UUID endedBy,
            @Nullable String endReason,
            long version
    ) {

        static RelationResponse of(CoachingRelation relation) {
            return new RelationResponse(
                    relation.getId(), relation.getTrainerUserId(), relation.getClientUserId(),
                    relation.getStatus(), relation.getRequestedBy(), relation.getRequestMessage(),
                    relation.getCreatedAt(), relation.getStartedAt(), relation.getEndedAt(),
                    relation.getEndedBy(), relation.getEndReason(), relation.version());
        }
    }

    /**
     * docs/31 item 46: every list is served a page at a time, in the one envelope every list uses.
     *
     * <p>This module kept a copy of that envelope for as long as it had no route needing the shared
     * one. The trainer's client list needs it, so the copy is gone — two records with the same six
     * fields is a shape that drifts.
     */
    static PageResponse<RelationResponse> pageOf(Page<CoachingRelation> source) {
        return PageResponse.from(source.map(RelationResponse::of));
    }
}
