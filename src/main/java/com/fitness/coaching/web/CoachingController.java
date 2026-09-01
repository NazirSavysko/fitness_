package com.fitness.coaching.web;

import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.coaching.internal.service.CoachingService;
import com.fitness.shared.web.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The two sides of a collaboration, as endpoints.
 *
 * <pre>
 * POST /api/v1/coaching/requests      a client asks a trainer
 * POST /api/v1/coaching/invitations   a trainer invites somebody
 * POST /api/v1/coaching/{id}/accept   the recipient agrees
 * POST /api/v1/coaching/{id}/decline  the recipient refuses
 * POST /api/v1/coaching/{id}/cancel   the sender takes it back
 * POST /api/v1/coaching/{id}/end      either side ends an active one
 * GET  /api/v1/coaching               everything this person is party to, paginated
 * GET  /api/v1/coaching/{id}
 * </pre>
 *
 * <p>Somebody else's relationship answers 404 rather than 403: a stranger learns nothing about who
 * trains with whom.
 *
 * <p>There is no trainer directory here. Searching trainers reads profile data, which belongs to
 * {@code user}.
 */
@RestController
@RequestMapping("/api/{version}/coaching")
@PreAuthorize("@coachingWebAccess.emailVerified()")
@RequiredArgsConstructor
public class CoachingController {

    private final CoachingService coaching;

    @PostMapping(path = "/requests", version = "1")
    public ResponseEntity<CoachingDtos.RelationResponse> request(
            @Valid @RequestBody CoachingDtos.RequestTrainerRequest request) {
        return created(CoachingDtos.RelationResponse.of(
                coaching.requestTrainer(request.trainerId(), request.message())));
    }

    @PostMapping(path = "/invitations", version = "1")
    public ResponseEntity<CoachingDtos.RelationResponse> invite(
            @Valid @RequestBody CoachingDtos.InviteClientRequest request) {
        return created(CoachingDtos.RelationResponse.of(
                coaching.inviteClient(request.clientId(), request.message())));
    }

    @PostMapping(path = "/{relationId}/accept", version = "1")
    public CoachingDtos.RelationResponse accept(@PathVariable UUID relationId) {
        return CoachingDtos.RelationResponse.of(coaching.accept(relationId));
    }

    @PostMapping(path = "/{relationId}/decline", version = "1")
    public CoachingDtos.RelationResponse decline(@PathVariable UUID relationId) {
        return CoachingDtos.RelationResponse.of(coaching.decline(relationId));
    }

    @PostMapping(path = "/{relationId}/cancel", version = "1")
    public CoachingDtos.RelationResponse cancel(@PathVariable UUID relationId) {
        return CoachingDtos.RelationResponse.of(coaching.cancel(relationId));
    }

    @PostMapping(path = "/{relationId}/end", version = "1")
    public CoachingDtos.RelationResponse end(
            @PathVariable UUID relationId,
            @RequestBody(required = false) CoachingDtos.@org.jspecify.annotations.Nullable
                    TerminateRequest request) {
        return CoachingDtos.RelationResponse.of(
                coaching.terminate(relationId, request == null ? null : request.reason()));
    }

    @GetMapping(version = "1")
    public PageResponse<CoachingDtos.RelationResponse> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return CoachingDtos.pageOf(coaching.list(PageRequest.of(page, size)));
    }

    @GetMapping(path = "/{relationId}", version = "1")
    public CoachingDtos.RelationResponse get(@PathVariable UUID relationId) {
        return CoachingDtos.RelationResponse.of(coaching.get(relationId));
    }

    private static ResponseEntity<CoachingDtos.RelationResponse> created(
            CoachingDtos.RelationResponse response) {
        return ResponseEntity.created(URI.create("/api/v1/coaching/" + response.id())).body(response);
    }

    /** The only check the transport layer performs; the rules live in the service. */
    @Component("coachingWebAccess")
    @RequiredArgsConstructor
    static class CoachingWebAccess {

        private final CurrentUserProvider currentUserProvider;

        public boolean emailVerified() {
            return currentUserProvider.requireCurrentUser().emailVerified();
        }
    }
}
