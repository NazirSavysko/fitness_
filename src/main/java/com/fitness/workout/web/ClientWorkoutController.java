package com.fitness.workout.web;

import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.shared.web.PageResponse;
import com.fitness.workout.api.WeeklySummary;
import com.fitness.workout.api.WorkoutSummary;
import com.fitness.workout.internal.service.ClientActivityService;
import com.fitness.workout.internal.service.WorkoutSessionService;
import com.fitness.workout.internal.service.WorkoutStatsService;
import com.fitness.workout.spi.CoachingPort;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Steps 1 and 3 of docs/09 §9.4: what a client has been doing, and the sessions of one week.
 *
 * <p>The two {@code {clientId}} routes are guarded by the interceptor {@code coaching} registers, so
 * a caller who is not this person's active trainer never reaches the handler. The activity endpoint
 * has no {@code clientId} in its path — it takes a list — so it asks the question itself, once for
 * the whole list, and silently drops the identifiers it may not answer for.
 */
@RestController
@RequiredArgsConstructor
public class ClientWorkoutController {

    private final ClientActivityService activity;
    private final WorkoutStatsService stats;
    private final WorkoutSessionService sessions;
    private final CoachingPort coaching;
    private final CurrentUserProvider currentUsers;

    /**
     * docs/49 §4.2: a POST because the identifier list can be long, and a URL length limit is a bad
     * reason for a screen to stop working.
     */
    @PostMapping(path = "/api/{version}/trainer/clients/activity", version = "1")
    public List<ClientActivityService.ClientActivityView> activity(
            @Valid @RequestBody ClientActivityRequest request) {
        return activity.activityOf(
                currentUsers.requireCurrentUser().userId(),
                request.clientIds(),
                coaching::activeClientsAmong);
    }

    /**
     * docs/09 §9.4 step 2: the weekly breakdown under the client card.
     *
     * <p>The same implementation as {@code /workouts/stats/weeks} — only the subject differs. Two
     * implementations would disagree inside a month and the trainer would be the one to notice.
     *
     * <p>Weeks come out in the client's own reckoning: each session stores the timezone the person
     * was standing in and its date was fixed then, so a trainer in another country reads exactly the
     * weeks their client sees.
     */
    @GetMapping(path = "/api/{version}/clients/{clientId}/weeks", version = "1")
    public List<WeeklySummary> weeks(
            @PathVariable UUID clientId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @Nullable LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @Nullable LocalDate to) {
        return stats.weeksOf(clientId, from, to);
    }

    /** docs/09 §9.4 step 3: the sessions inside one week, opened from the row above. */
    @GetMapping(path = "/api/{version}/clients/{clientId}/workouts", version = "1")
    public PageResponse<WorkoutSummary> workouts(
            @PathVariable UUID clientId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @Nullable LocalDate weekStart,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return PageResponse.from(
                sessions.historyOfClient(clientId, weekStart, PageRequest.of(page, size)));
    }

    /** At most {@link ClientActivityService#MAXIMUM_CLIENTS} identifiers, and never an empty list. */
    public record ClientActivityRequest(@NotEmpty List<UUID> clientIds) {
    }
}
