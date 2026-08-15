package com.fitness.plan.web;

import com.fitness.plan.internal.service.PlanDayService;
import com.fitness.plan.web.dto.PlanRequests;
import com.fitness.plan.web.dto.PlanResponses;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Training day endpoints, addressed by the day's own identifier rather than nested under a plan. */
@RestController
@RequestMapping("/api/{version}/plan-days")
@PreAuthorize("@planWebAccess.emailVerified()")
@RequiredArgsConstructor
public class PlanDayController {

    private final PlanDayService days;

    @GetMapping(path = "/{dayId}", version = "1")
    public PlanResponses.DayResponse get(@PathVariable UUID dayId) {
        return PlanWebMapper.toDay(days.get(dayId));
    }

    @PatchMapping(path = "/{dayId}", version = "1")
    public PlanResponses.DayResponse update(
            @PathVariable UUID dayId,
            @Valid @RequestBody PlanRequests.DayRequest request) {
        return PlanWebMapper.toDay(days.update(dayId, PlanWebMapper.toDayCommand(request)));
    }

    /** Without a target programme the day is duplicated in place; with one it is copied across. */
    @PostMapping(path = "/{dayId}/copy", version = "1")
    public ResponseEntity<PlanResponses.DayResponse> copy(
            @PathVariable UUID dayId,
            @RequestBody(required = false) PlanRequests.@Nullable CopyDayRequest request) {
        PlanResponses.DayResponse copy = PlanWebMapper.toDay(
                days.copy(dayId, request == null ? null : request.targetPlanId()));
        return ResponseEntity.created(URI.create("/api/v1/plan-days/" + copy.id())).body(copy);
    }

    @DeleteMapping(path = "/{dayId}", version = "1")
    public ResponseEntity<Void> delete(@PathVariable UUID dayId) {
        days.delete(dayId);
        return ResponseEntity.noContent().build();
    }

    /** Adding an exercise creates a block of type {@code SINGLE} around it (docs/06 §6.2). */
    @PostMapping(path = "/{dayId}/blocks", version = "1")
    public ResponseEntity<PlanResponses.BlockResponse> addBlock(
            @PathVariable UUID dayId,
            @Valid @RequestBody PlanRequests.AddExerciseRequest request) {
        PlanResponses.BlockResponse block = PlanWebMapper.toBlock(
                days.addExercise(dayId, PlanWebMapper.toAddCommand(request)));
        return ResponseEntity.created(URI.create("/api/v1/plan-blocks/" + block.id())).body(block);
    }

    @PutMapping(path = "/{dayId}/blocks/order", version = "1")
    public PlanResponses.DayResponse reorderBlocks(
            @PathVariable UUID dayId,
            @Valid @RequestBody PlanRequests.ReorderRequest request) {
        return PlanWebMapper.toDay(days.reorderBlocks(dayId, request.orderedIds()));
    }

    /** Two or more single blocks become one superset, triset or giant set (docs/06 §6.3). */
    @PostMapping(path = "/{dayId}/blocks/merge", version = "1")
    public PlanResponses.BlockResponse merge(
            @PathVariable UUID dayId,
            @Valid @RequestBody PlanRequests.MergeBlocksRequest request) {
        return PlanWebMapper.toBlock(days.merge(dayId, PlanWebMapper.toMergeCommand(request)));
    }
}
