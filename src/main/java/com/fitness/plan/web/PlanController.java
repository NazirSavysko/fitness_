package com.fitness.plan.web;

import com.fitness.shared.web.PageResponse;
import com.fitness.plan.internal.service.PlanService;
import com.fitness.plan.internal.service.PlanTemplateService;
import com.fitness.plan.web.dto.PlanRequests;
import com.fitness.plan.web.dto.PlanResponses;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Programme level endpoints. URLs stay two levels deep; deeper nodes have their own controllers. */
@RestController
@RequestMapping("/api/{version}/plans")
@PreAuthorize("@planWebAccess.emailVerified()")
@RequiredArgsConstructor
public class PlanController {

    private final PlanService plans;
    private final PlanTemplateService templates;

    @PostMapping(version = "1")
    public ResponseEntity<PlanResponses.PlanResponse> create(
            @Valid @RequestBody PlanRequests.PlanDetailsRequest request) {
        PlanResponses.PlanResponse created =
                PlanWebMapper.toPlan(plans.create(PlanWebMapper.toDetails(request)));
        return ResponseEntity.created(URI.create("/api/v1/plans/" + created.id())).body(created);
    }

    @GetMapping(version = "1")
    public PageResponse<PlanResponses.PlanResponse> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return PageResponse.from(plans.list(PageRequest.of(page, size)).map(PlanWebMapper::toPlan));
    }

    /** The whole tree in one response, produced by a bounded number of queries. */
    @GetMapping(path = "/{planId}", version = "1")
    public PlanResponses.PlanTreeResponse tree(@PathVariable UUID planId) {
        return PlanWebMapper.toTree(plans.tree(planId));
    }

    @PatchMapping(path = "/{planId}", version = "1")
    public PlanResponses.PlanResponse update(
            @PathVariable UUID planId,
            @Valid @RequestBody PlanRequests.PlanDetailsRequest request) {
        return PlanWebMapper.toPlan(plans.update(planId, PlanWebMapper.toDetails(request)));
    }

    @PostMapping(path = "/{planId}/activate", version = "1")
    public PlanResponses.PlanResponse activate(@PathVariable UUID planId) {
        return PlanWebMapper.toPlan(plans.activate(planId));
    }

    @PostMapping(path = "/{planId}/archive", version = "1")
    public PlanResponses.PlanResponse archive(@PathVariable UUID planId) {
        return PlanWebMapper.toPlan(plans.archive(planId));
    }

    /** docs/14 §14.3: an archived programme comes back as an inactive one. */
    @PostMapping(path = "/{planId}/restore", version = "1")
    public PlanResponses.PlanResponse restore(@PathVariable UUID planId) {
        return PlanWebMapper.toPlan(plans.restore(planId));
    }

    @PostMapping(path = "/{planId}/copy", version = "1")
    public ResponseEntity<PlanResponses.PlanResponse> copy(
            @PathVariable UUID planId,
            @Valid @RequestBody PlanRequests.CopyPlanRequest request) {
        PlanResponses.PlanResponse copy = PlanWebMapper.toPlan(plans.copy(planId, request.name()));
        return ResponseEntity.created(URI.create("/api/v1/plans/" + copy.id())).body(copy);
    }

    @DeleteMapping(path = "/{planId}", version = "1")
    public ResponseEntity<Void> delete(@PathVariable UUID planId) {
        plans.delete(planId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/{planId}/days", version = "1")
    public ResponseEntity<PlanResponses.DayResponse> addDay(
            @PathVariable UUID planId,
            @Valid @RequestBody PlanRequests.DayRequest request) {
        PlanResponses.DayResponse day =
                PlanWebMapper.toDay(plans.addDay(planId, PlanWebMapper.toDayCommand(request)));
        return ResponseEntity.created(URI.create("/api/v1/plan-days/" + day.id())).body(day);
    }

    /** The complete ordered array of day identifiers, not "move this one to position three". */
    @PutMapping(path = "/{planId}/days/order", version = "1")
    public PlanResponses.PlanTreeResponse reorderDays(
            @PathVariable UUID planId,
            @Valid @RequestBody PlanRequests.ReorderRequest request) {
        return PlanWebMapper.toTree(plans.reorderDays(planId, request.orderedIds()));
    }

    @PostMapping(path = "/{planId}/save-as-template", version = "1")
    public ResponseEntity<PlanResponses.PlanResponse> saveAsTemplate(
            @PathVariable UUID planId,
            @Valid @RequestBody PlanRequests.SaveAsTemplateRequest request) {
        PlanResponses.PlanResponse template =
                PlanWebMapper.toPlan(templates.saveAsTemplate(planId, request.name()));
        return ResponseEntity.created(URI.create("/api/v1/plans/" + template.id())).body(template);
    }
}
