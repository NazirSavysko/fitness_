package com.fitness.user.web;

import com.fitness.shared.web.PageResponse;
import com.fitness.user.internal.service.SpecializationAdminService;
import com.fitness.user.internal.service.SpecializationCommand;
import com.fitness.user.internal.service.SpecializationView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The specialisation reference data of docs/13 §13.1, administered where it lives.
 *
 * <p>Under {@code /api/v1/admin} like the exercise reference endpoints, so the audit interceptor of
 * {@code admin} records every change here without this module knowing that a log exists.
 */
@RestController
@RequestMapping("/api/{version}/admin/specializations")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminSpecializationController {

    private final SpecializationAdminService specializations;

    @GetMapping(version = "1")
    public PageResponse<SpecializationView> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return PageResponse.from(specializations.list(PageRequest.of(page, size)));
    }

    @GetMapping(path = "/{id}", version = "1")
    public SpecializationView get(@PathVariable UUID id) {
        return specializations.get(id);
    }

    @PostMapping(version = "1")
    public SpecializationView create(@Valid @RequestBody SpecializationRequest request) {
        return specializations.create(request.toCommand());
    }

    @PatchMapping(path = "/{id}", version = "1")
    public SpecializationView update(
            @PathVariable UUID id, @Valid @RequestBody SpecializationRequest request) {
        return specializations.update(id, request.toCommand());
    }

    @PostMapping(path = "/{id}/deactivate", version = "1")
    public SpecializationView deactivate(@PathVariable UUID id) {
        return specializations.deactivate(id);
    }

    /** Deliberately narrow: a code, a name, an order and whether it is offered. */
    public record SpecializationRequest(
            @NotBlank @Size(max = 64) String code,
            @NotBlank @Size(max = 100) String name,
            @Min(0) @Max(9999) int sortOrder,
            boolean active
    ) {

        SpecializationCommand toCommand() {
            return new SpecializationCommand(code, name, sortOrder, active);
        }
    }
}
