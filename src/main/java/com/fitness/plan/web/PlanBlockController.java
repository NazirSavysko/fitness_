package com.fitness.plan.web;

import com.fitness.plan.internal.service.PlanBlockService;
import com.fitness.plan.web.dto.PlanRequests;
import com.fitness.plan.web.dto.PlanResponses;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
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

/** Block endpoints. A block is addressed by its own identifier, never nested under plan and day. */
@RestController
@RequestMapping("/api/{version}/plan-blocks")
@PreAuthorize("@planWebAccess.emailVerified()")
@RequiredArgsConstructor
public class PlanBlockController {

    private final PlanBlockService blocks;

    @PatchMapping(path = "/{blockId}", version = "1")
    public PlanResponses.BlockResponse update(
            @PathVariable UUID blockId,
            @Valid @RequestBody PlanRequests.UpdateBlockRequest request) {
        return PlanWebMapper.toBlock(blocks.update(blockId, PlanWebMapper.toBlockCommand(request)));
    }

    /** The reverse of a merge: the exercises come back out as single blocks, in place and in order. */
    @PostMapping(path = "/{blockId}/split", version = "1")
    public List<PlanResponses.BlockResponse> split(@PathVariable UUID blockId) {
        return blocks.split(blockId).stream().map(PlanWebMapper::toBlock).toList();
    }

    @DeleteMapping(path = "/{blockId}", version = "1")
    public ResponseEntity<Void> delete(@PathVariable UUID blockId) {
        blocks.delete(blockId);
        return ResponseEntity.noContent().build();
    }

    /** A second exercise turns a single block into a superset; the domain decides the new type. */
    @PostMapping(path = "/{blockId}/exercises", version = "1")
    public ResponseEntity<PlanResponses.BlockResponse> addExercise(
            @PathVariable UUID blockId,
            @Valid @RequestBody PlanRequests.AddExerciseRequest request) {
        PlanResponses.BlockResponse block = PlanWebMapper.toBlock(
                blocks.addExercise(blockId, PlanWebMapper.toAddCommand(request)));
        return ResponseEntity.created(URI.create("/api/v1/plan-blocks/" + block.id())).body(block);
    }

    @PutMapping(path = "/{blockId}/exercises/order", version = "1")
    public PlanResponses.BlockResponse reorderExercises(
            @PathVariable UUID blockId,
            @Valid @RequestBody PlanRequests.ReorderRequest request) {
        return PlanWebMapper.toBlock(blocks.reorderExercises(blockId, request.orderedIds()));
    }
}
