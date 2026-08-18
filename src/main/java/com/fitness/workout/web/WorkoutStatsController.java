package com.fitness.workout.web;

import com.fitness.shared.web.PageResponse;
import com.fitness.workout.api.PeriodTotals;
import com.fitness.workout.api.PersonalRecordSummary;
import com.fitness.workout.api.ProgressMetric;
import com.fitness.workout.api.ProgressPoint;
import com.fitness.workout.api.WeeklySummary;
import com.fitness.workout.internal.service.PersonalRecordService;
import com.fitness.workout.internal.service.WorkoutAccessRules;
import com.fitness.workout.internal.service.WorkoutStatsService;
import com.fitness.workout.web.dto.WorkoutResponses;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * docs/08 §8.7, for the person themselves. The trainer-facing versions of these are prompt 48; the
 * shapes here are already the ones that view will need, so it is built once.
 *
 * <p>Every range is bounded. A missing {@code from} or {@code to} means the last twelve weeks, not
 * everything ever recorded.
 */
@RestController
@RequestMapping("/api/{version}/me")
@PreAuthorize("@workoutWebAccess.emailVerified()")
@RequiredArgsConstructor
public class WorkoutStatsController {

    private final WorkoutStatsService stats;
    private final PersonalRecordService records;
    private final WorkoutAccessRules access;

    @GetMapping(path = "/stats/summary", version = "1")
    public PeriodTotals summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @Nullable LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @Nullable LocalDate to) {
        return stats.summary(from, to);
    }

    /** Weeks start on Monday, in the timezone the sessions were actually recorded in. */
    @GetMapping(path = "/stats/weeks", version = "1")
    public List<WeeklySummary> weeks(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @Nullable LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @Nullable LocalDate to) {
        return stats.weeks(from, to);
    }

    @GetMapping(path = "/stats/exercises/{exerciseId}", version = "1")
    public List<ProgressPoint> progress(
            @PathVariable UUID exerciseId,
            @RequestParam(required = false) @Nullable ProgressMetric metric,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @Nullable LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @Nullable LocalDate to) {
        return stats.progress(exerciseId, metric, from, to);
    }

    @GetMapping(path = "/stats/streak", version = "1")
    public WorkoutResponses.StreakResponse streak() {
        return new WorkoutResponses.StreakResponse(stats.streakWeeks());
    }

    @GetMapping(path = "/records", version = "1")
    public PageResponse<PersonalRecordSummary> allRecords(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return PageResponse.from(records.listAll(
                access.requireVerifiedUser().userId(), PageRequest.of(page, size)));
    }

    @GetMapping(path = "/records/{exerciseId}", version = "1")
    public List<PersonalRecordSummary> recordsFor(@PathVariable UUID exerciseId) {
        return records.listFor(access.requireVerifiedUser().userId(), exerciseId);
    }
}
