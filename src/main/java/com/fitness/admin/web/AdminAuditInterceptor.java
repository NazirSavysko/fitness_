package com.fitness.admin.web;

import com.fitness.admin.internal.service.AdminAuditLog;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

/**
 * The safety net under docs/13 §13.3: <strong>no administrative change goes unrecorded.</strong>
 *
 * <p>The services in this module write their own entry inside the transaction that made the change,
 * which is the arrangement docs/53 §7 asks for. But half the administrative surface is not in this
 * module: the common catalogue is administered in {@code exercise} and the specialisations in
 * {@code user}, because those modules own the tables and nothing above them may reach in. Those
 * modules cannot write to this log — {@code admin} sits at level 8 and calling upwards would invert
 * the whole dependency order of docs/20 §20.3.
 *
 * <p>So the request is what gets recorded. After a mutating request under {@code /api/*&#47;admin}
 * has succeeded, this interceptor writes an entry unless one already exists for it — and an entry
 * already exists whenever a service in this module wrote one. The result is that adding an
 * administrative endpoint anywhere in the application produces a log entry without its author doing
 * anything, which is the only version of "every action is logged" that survives contact with a
 * growing codebase.
 *
 * <p>Its one weakness is honest: an entry written here lands after the action's own transaction has
 * committed, so a database failure between the two would lose the entry rather than the action. The
 * actions where that matters most — blocking above all — are this module's own and are recorded
 * transactionally.
 */
@Slf4j
@RequiredArgsConstructor
public class AdminAuditInterceptor implements HandlerInterceptor {

    private static final Set<String> MUTATING = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final AdminAuditLog audit;

    @Override
    public void afterCompletion(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler,
            @Nullable Exception failure) {
        if (!MUTATING.contains(request.getMethod().toUpperCase(Locale.ROOT))) {
            return;
        }
        // docs/53 §10 test 17: a failed action writes no entry. The log says what happened, and an
        // attempt that changed nothing did not happen.
        if (failure != null || response.getStatus() < 200 || response.getStatus() >= 300) {
            return;
        }
        if (Boolean.TRUE.equals(request.getAttribute(AdminAuditLog.RECORDED_ATTRIBUTE))) {
            return;
        }
        try {
            audit.recordRequest(action(request), targetType(request), targetId(request), address(request));
        } catch (RuntimeException problem) {
            // The change is already committed; losing the log line is bad, losing the response as
            // well would be worse and would tell the administrator nothing useful.
            log.error("An administrative action could not be written to the audit log", problem);
        }
    }

    /**
     * The request that made the change: its method and the route it matched, not the URL it
     * arrived at.
     *
     * <p>The route rather than a name from a mapping table, because a table has to be extended
     * whenever an endpoint is added and this exists precisely so that nothing has to be remembered.
     * The pattern also keeps identifiers out of the action column, where they would make filtering
     * by action useless — the identifier has a column of its own.
     */
    private static String action(HttpServletRequest request) {
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return request.getMethod() + " " + (pattern == null ? request.getRequestURI() : pattern);
    }

    /** The segment after {@code /admin/}: {@code exercises}, {@code specializations}, and so on. */
    private static String targetType(HttpServletRequest request) {
        String path = request.getRequestURI();
        int marker = path.indexOf("/admin/");
        if (marker < 0) {
            return "ADMIN";
        }
        String remainder = path.substring(marker + "/admin/".length());
        int slash = remainder.indexOf('/');
        String segment = slash < 0 ? remainder : remainder.substring(0, slash);
        return segment.isBlank() ? "ADMIN" : segment.toUpperCase(Locale.ROOT);
    }

    /** The first identifier in the path, which is the object acted on for every route we have. */
    private static @Nullable UUID targetId(HttpServletRequest request) {
        for (String segment : request.getRequestURI().split("/")) {
            try {
                return UUID.fromString(segment);
            } catch (IllegalArgumentException notAnIdentifier) {
                // Ordinary: most segments are words. Keep looking.
            }
        }
        return null;
    }

    private static @Nullable String address(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        return remote == null || remote.isBlank() ? null : remote;
    }
}
