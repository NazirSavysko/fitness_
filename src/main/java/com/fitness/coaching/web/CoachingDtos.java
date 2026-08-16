package com.fitness.coaching.web;

import com.fitness.coaching.api.RelationStatus;
import com.fitness.coaching.internal.domain.CoachingRelation;
import com.fitness.coaching.internal.domain.RequestedBy;
import com.fitness.shared.validation.SafeRichText;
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

    /** docs/31 item 46: every list is served a page at a time. */
    public record PageResponse<T>(
            List<T> items, int page, int size, long totalElements, int totalPages, boolean hasNext) {

        public PageResponse {
            items = List.copyOf(items);
        }

        static PageResponse<RelationResponse> from(Page<CoachingRelation> source) {
            return new PageResponse<>(
                    source.getContent().stream().map(RelationResponse::of).toList(),
                    source.getNumber(), source.getSize(), source.getTotalElements(),
                    source.getTotalPages(), source.hasNext());
        }
    }
}
