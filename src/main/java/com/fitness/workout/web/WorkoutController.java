package com.fitness.workout.web;

import com.fitness.shared.web.PageResponse;
import com.fitness.workout.api.WorkoutStatus;
import com.fitness.workout.api.WorkoutSummary;
import com.fitness.workout.internal.service.IngestionOutcome;
import com.fitness.workout.internal.service.WorkoutRejections;
import com.fitness.workout.internal.service.WorkoutSessionService;
import com.fitness.workout.web.dto.WorkoutRequests;
import com.fitness.workout.web.dto.WorkoutResponses;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The ingestion contract the offline client is written against.
 *
 * <pre>
 * POST /api/v1/workouts                   start, identifier supplied by the client
 * PUT  /api/v1/workouts/{id}              the whole session, idempotent
 * POST /api/v1/workouts/{id}/finish       compute the metrics and seal it
 * POST /api/v1/workouts/{id}/cancel       discard it
 * GET  /api/v1/workouts/{id}              read one session in full
 * GET  /api/v1/workouts                   paginated history
 * GET  /api/v1/workouts/in-progress       the session to resume, if any
 * </pre>
 *
 * <p>Submitting a session that is already recorded answers 200 with the stored version and
 * {@code alreadyRecorded: true}: nothing was written. Somebody in a tunnel pressing save five times
 * gets one session.
 */
@RestController
@RequestMapping("/api/{version}/workouts")
@PreAuthorize("@workoutWebAccess.emailVerified()")
@RequiredArgsConstructor
public class WorkoutController {

    private final WorkoutSessionService sessions;

    @PostMapping(version = "1")
    public ResponseEntity<WorkoutResponses.IngestionResponse> start(
            @Valid @RequestBody WorkoutRequests.StartWorkoutRequest request) {
        return respond(sessions.start(WorkoutWebMapper.toStartCommand(request)));
    }

    @PutMapping(path = "/{workoutId}", version = "1")
    public ResponseEntity<WorkoutResponses.IngestionResponse> submit(
            @PathVariable UUID workoutId,
            @Valid @RequestBody WorkoutRequests.SubmitWorkoutRequest request) {
        return respond(sessions.submit(WorkoutWebMapper.toSubmitCommand(workoutId, request)));
    }

    @PostMapping(path = "/{workoutId}/finish", version = "1")
    public ResponseEntity<WorkoutResponses.IngestionResponse> finish(
            @PathVariable UUID workoutId,
            @Valid @RequestBody WorkoutRequests.FinishWorkoutRequest request) {
        return respond(sessions.finish(workoutId, request.finishedAt()));
    }

    @PostMapping(path = "/{workoutId}/cancel", version = "1")
    public ResponseEntity<WorkoutResponses.IngestionResponse> cancel(@PathVariable UUID workoutId) {
        return respond(sessions.cancel(workoutId));
    }

    @GetMapping(path = "/{workoutId}", version = "1")
    public WorkoutResponses.SessionResponse read(@PathVariable UUID workoutId) {
        return WorkoutWebMapper.toSession(sessions.read(workoutId));
    }

    /**
     * docs/08 §8.7. Reads stored session-level values only — the tree of one session is a separate
     * request, so a page of history costs the same whether each session holds five sets or fifty.
     */
    @GetMapping(version = "1")
    public PageResponse<WorkoutSummary> history(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @Nullable LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @Nullable LocalDate to,
            @RequestParam(required = false) @Nullable UUID exerciseId,
            @RequestParam(required = false) @Nullable WorkoutStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return PageResponse.from(
                sessions.history(from, to, exerciseId, status, PageRequest.of(page, size)));
    }

    /** Lets a client that lost its local copy find the session it should resume. */
    @GetMapping(path = "/in-progress", version = "1")
    public WorkoutResponses.InProgressResponse inProgress() {
        return new WorkoutResponses.InProgressResponse(sessions.inProgressSessionId().orElse(null));
    }

    private static ResponseEntity<WorkoutResponses.IngestionResponse> respond(IngestionOutcome outcome) {
        return switch (outcome) {
            case IngestionOutcome.Created created -> ResponseEntity
                    .created(URI.create("/api/v1/workouts/" + created.session().id()))
                    .body(new WorkoutResponses.IngestionResponse(
                            true, false, WorkoutWebMapper.toSession(created.session()), List.of()));
            case IngestionOutcome.Updated updated -> ResponseEntity.ok(
                    new WorkoutResponses.IngestionResponse(
                            false, false, WorkoutWebMapper.toSession(updated.session()),
                            updated.personalRecords().stream()
                                    .map(WorkoutWebMapper::toPersonalRecord).toList()));
            case IngestionOutcome.AlreadyRecorded recorded -> ResponseEntity.ok(
                    new WorkoutResponses.IngestionResponse(
                            false, true, WorkoutWebMapper.toSession(recorded.session()), List.of()));
            case IngestionOutcome.Rejected rejected -> throw WorkoutRejections.toException(rejected);
        };
    }
}
