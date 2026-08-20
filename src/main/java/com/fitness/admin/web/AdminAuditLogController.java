package com.fitness.admin.web;

import com.fitness.admin.internal.service.AdminAuditEntry;
import com.fitness.admin.internal.service.AdminAuditQuery;
import com.fitness.admin.internal.service.AdminAuditQueryService;
import com.fitness.shared.web.PageResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reading the journal (docs/13 §13.3). Read-only by construction: there is no other method here,
 * and the database would refuse one.
 */
@RestController
@RequestMapping("/api/{version}/admin/audit-log")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminAuditLogController {

    private final AdminAuditQueryService entries;

    @GetMapping(version = "1")
    public PageResponse<AdminAuditEntry> list(
            @RequestParam(required = false) @Nullable UUID adminUserId,
            @RequestParam(required = false) @Nullable String action,
            @RequestParam(required = false) @Nullable UUID targetId,
            @RequestParam(required = false) @Nullable Instant from,
            @RequestParam(required = false) @Nullable Instant to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        AdminAuditQuery query = new AdminAuditQuery(adminUserId, action, targetId, from, to);
        return PageResponse.from(entries.search(query, PageRequest.of(page, size)));
    }
}
