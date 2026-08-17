package com.fitness.plan.web;

import com.fitness.shared.web.PageResponse;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Trainer only. Applying a template produces an independent copy, never a link (docs/05 §5.3). */
@RestController
@RequestMapping("/api/{version}/plan-templates")
@PreAuthorize("@planWebAccess.emailVerified()")
@RequiredArgsConstructor
public class PlanTemplateController {

    private final PlanTemplateService templates;

    @GetMapping(version = "1")
    public PageResponse<PlanResponses.PlanResponse> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return PageResponse.from(templates.list(PageRequest.of(page, size)).map(PlanWebMapper::toPlan));
    }

    @PostMapping(path = "/{templateId}/apply", version = "1")
    public ResponseEntity<PlanResponses.PlanResponse> apply(
            @PathVariable UUID templateId,
            @Valid @RequestBody PlanRequests.ApplyTemplateRequest request) {
        PlanResponses.PlanResponse applied = PlanWebMapper.toPlan(
                templates.apply(templateId, request.clientId(), request.name()));
        return ResponseEntity.created(URI.create("/api/v1/plans/" + applied.id())).body(applied);
    }
}
