package com.fitness.plan.web;

import com.fitness.plan.internal.service.PlanExerciseService;
import com.fitness.plan.web.dto.PlanRequests;
import com.fitness.plan.web.dto.PlanResponses;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Planned exercise endpoints. Sets are replaced whole rather than edited one by one: the list is
 * short, the client holds it in local state, and per-set endpoints would be fiddly for no benefit.
 */
@RestController
@RequestMapping("/api/{version}/plan-exercises")
@PreAuthorize("@planWebAccess.emailVerified()")
@RequiredArgsConstructor
public class PlanExerciseController {

    private final PlanExerciseService exercises;

    @PatchMapping(path = "/{planExerciseId}", version = "1")
    public PlanResponses.ExerciseResponse update(
            @PathVariable UUID planExerciseId,
            @Valid @RequestBody PlanRequests.UpdateExerciseRequest request) {
        return PlanWebMapper.toExercise(
                exercises.update(planExerciseId, PlanWebMapper.toUpdateCommand(request)));
    }

    @DeleteMapping(path = "/{planExerciseId}", version = "1")
    public ResponseEntity<Void> delete(@PathVariable UUID planExerciseId) {
        exercises.delete(planExerciseId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/{planExerciseId}/mode", version = "1")
    public PlanResponses.ExerciseResponse mode(
            @PathVariable UUID planExerciseId,
            @Valid @RequestBody PlanRequests.SetModeRequest request) {
        boolean detailed = request.mode() == PlanRequests.SetModeRequest.SetMode.DETAILED;
        return PlanWebMapper.toExercise(exercises.switchMode(planExerciseId, detailed));
    }

    @PutMapping(path = "/{planExerciseId}/sets", version = "1")
    public PlanResponses.ExerciseResponse replaceSets(
            @PathVariable UUID planExerciseId,
            @Valid @RequestBody PlanRequests.ReplaceSetsRequest request) {
        return PlanWebMapper.toExercise(
                exercises.replaceSets(planExerciseId, PlanWebMapper.toPlannedSets(request)));
    }
}
