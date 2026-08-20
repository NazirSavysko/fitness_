package com.fitness.admin.web;

import com.fitness.admin.internal.service.AdminAccountCard;
import com.fitness.admin.internal.service.AdminAccountListItem;
import com.fitness.admin.internal.service.AdminAccountQuery;
import com.fitness.admin.internal.service.AdminAccountService;
import com.fitness.admin.web.dto.BlockAccountRequest;
import com.fitness.auth.api.AccountState;
import com.fitness.auth.api.ApplicationRole;
import com.fitness.shared.web.PageResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The account endpoints of docs/13 §13.1.
 *
 * <p>{@code @PreAuthorize} on the class, so the rule is method security rather than a URL pattern
 * somebody could route around. docs/53 §4 asks for exactly that, and the {@code /api/**} matcher in
 * the security chain only proves that <em>somebody</em> is signed in.
 *
 * <p>There is no endpoint here that grants {@code ADMIN} — docs/13 §13.5 says that role is assigned
 * by hand outside the application — and none that returns anything belonging to the account holder.
 */
@RestController
@RequestMapping("/api/{version}/admin/accounts")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminAccountController {

    private final AdminAccountService accounts;

    @GetMapping(version = "1")
    public PageResponse<AdminAccountListItem> list(
            @RequestParam(required = false) @Nullable String search,
            @RequestParam(required = false) @Nullable ApplicationRole role,
            @RequestParam(required = false) @Nullable AccountState status,
            @RequestParam(required = false) @Nullable Instant registeredFrom,
            @RequestParam(required = false) @Nullable Instant registeredTo,
            @RequestParam(required = false) @Nullable Instant activeSince,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        AdminAccountQuery query = new AdminAccountQuery(
                search, role, status, registeredFrom, registeredTo, activeSince);
        return PageResponse.from(accounts.list(query, PageRequest.of(page, size)));
    }

    @GetMapping(path = "/{accountId}", version = "1")
    public AdminAccountCard card(@PathVariable UUID accountId) {
        return accounts.card(accountId);
    }

    @PostMapping(path = "/{accountId}/block", version = "1")
    public ResponseEntity<Void> block(
            @PathVariable UUID accountId,
            @Valid @RequestBody BlockAccountRequest request,
            HttpServletRequest http) {
        accounts.block(accountId, request.reason(), address(http));
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/{accountId}/unblock", version = "1")
    public ResponseEntity<Void> unblock(@PathVariable UUID accountId, HttpServletRequest http) {
        accounts.unblock(accountId, address(http));
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/{accountId}/roles/trainer", version = "1")
    public ResponseEntity<Void> grantTrainer(@PathVariable UUID accountId, HttpServletRequest http) {
        accounts.grantTrainerRole(accountId, address(http));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping(path = "/{accountId}/roles/trainer", version = "1")
    public ResponseEntity<Void> revokeTrainer(@PathVariable UUID accountId, HttpServletRequest http) {
        accounts.revokeTrainerRole(accountId, address(http));
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/{accountId}/cancel-deletion", version = "1")
    public ResponseEntity<Void> cancelDeletion(
            @PathVariable UUID accountId, HttpServletRequest http) {
        accounts.cancelDeletion(accountId, address(http));
        return ResponseEntity.noContent().build();
    }

    private static @Nullable String address(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        return remote == null || remote.isBlank() ? null : remote;
    }
}
