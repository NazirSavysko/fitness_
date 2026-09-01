package com.fitness.coaching.web;

import com.fitness.auth.api.CurrentUserProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Runs {@link ClientAccessGuard} in front of every {@code {clientId}} endpoint, whichever module
 * serves it.
 *
 * <p>docs/49 §2 calls the architecture test that catches an unguarded endpoint "the deliverable that
 * matters most". This is that guarantee made structural instead: the seven endpoints of docs/09 §9.4
 * live in {@code user}, {@code plan} and {@code workout}, and none of those may call
 * {@code coaching} at the web layer without inverting the hierarchy — {@code user} sits at level 2
 * and {@code coaching} at level 3. Rather than give each module its own copy of the check, the
 * module that <em>owns</em> the answer puts it in front of all of them. An endpoint added in six
 * months is guarded the moment its path matches, with nobody having to remember.
 *
 * <p>{@code ClientAccessRoutesTest} asserts that every route carrying a {@code clientId} falls under
 * the registered pattern, so a path that dodges the interceptor fails the build.
 */
@RequiredArgsConstructor
public class ClientAccessInterceptor implements HandlerInterceptor {

    /** The variable that means "somebody else's data". */
    static final String CLIENT_ID = "clientId";

    private final ClientAccessGuard guard;
    private final CurrentUserProvider currentUsers;

    @Override
    public boolean preHandle(
            HttpServletRequest request, HttpServletResponse response, Object handler) {
        UUID clientId = clientIdOf(request);
        if (clientId == null) {
            return true;
        }
        guard.requireActiveClient(currentUsers.requireCurrentUser().userId(), clientId);
        return true;
    }

    /**
     * The path variable, or {@code null} when this route has none.
     *
     * <p>A malformed identifier is left alone rather than refused: it is not a client anybody could
     * have access to, and the handler's own binding reports it far better than a guard can.
     */
    private static @Nullable UUID clientIdOf(HttpServletRequest request) {
        Object variables = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (!(variables instanceof Map<?, ?> byName)) {
            return null;
        }
        Object raw = byName.get(CLIENT_ID);
        if (raw == null) {
            return null;
        }
        try {
            return UUID.fromString(raw.toString());
        } catch (IllegalArgumentException notAnIdentifier) {
            return null;
        }
    }
}
