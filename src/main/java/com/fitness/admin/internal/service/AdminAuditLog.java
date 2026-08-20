package com.fitness.admin.internal.service;

import com.fitness.admin.internal.domain.AdminAction;
import com.fitness.admin.internal.domain.AdminActionLog;
import com.fitness.admin.internal.repository.AdminActionLogRepository;
import com.fitness.auth.api.CurrentUserProvider;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * The single point every administrative action passes through (docs/13 §13.3).
 *
 * <p>Twelve endpoints each remembering to log is eleven opportunities to forget, so there is one
 * method and one interceptor behind it. Written in the <strong>same transaction as the action</strong>:
 * if the action succeeded the entry exists, and if the entry cannot be written the action does not
 * happen — the two commit together or neither does.
 *
 * <p>Recording also leaves a mark on the request, which is how {@code AdminAuditInterceptor} knows
 * that an administrative request served by another module still needs an entry. The mark, not a
 * list of endpoints: a list would have to be maintained, and the whole point is that nothing here
 * has to be remembered.
 */
@Service
@RequiredArgsConstructor
public class AdminAuditLog {

    /** Set on the request once an entry has been written for it. */
    public static final String RECORDED_ATTRIBUTE = "com.fitness.admin.auditRecorded";

    private final AdminActionLogRepository entries;
    private final CurrentUserProvider currentUsers;
    private final Clock clock;

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void record(
            AdminAction action,
            String targetType,
            @Nullable UUID targetId,
            @Nullable String reason,
            @Nullable String ipAddress) {
        write(action.name(), targetType, targetId, reason, ipAddress);
    }

    /**
     * An entry for an administrative request this module did not serve.
     *
     * <p>The action is the request itself — its method and the route it matched — because the
     * catalogue and the reference data live in other modules and this module has no vocabulary for
     * what they do. A request signature is precise, needs no mapping table that somebody has to
     * extend whenever an endpoint is added, and reads perfectly well in the log.
     */
    @Transactional
    public void recordRequest(
            String action, String targetType, @Nullable UUID targetId, @Nullable String ipAddress) {
        write(action, targetType, targetId, null, ipAddress);
    }

    private void write(
            String action,
            String targetType,
            @Nullable UUID targetId,
            @Nullable String reason,
            @Nullable String ipAddress) {
        entries.save(new AdminActionLog(
                UUID.randomUUID(),
                currentUsers.requireCurrentUser().userId(),
                action,
                targetType,
                targetId,
                reason,
                ipAddress,
                clock.instant()));
        markRecorded();
    }

    private static void markRecorded() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes != null) {
            attributes.setAttribute(RECORDED_ATTRIBUTE, Boolean.TRUE, RequestAttributes.SCOPE_REQUEST);
        }
    }
}
