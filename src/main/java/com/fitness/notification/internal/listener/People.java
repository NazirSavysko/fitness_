package com.fitness.notification.internal.listener;

import com.fitness.user.api.UserFacade;
import com.fitness.user.api.UserSummary;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The other person's name, which is the one thing these events do not carry and the one thing
 * nearly every sentence about them needs.
 *
 * <p>docs/12 §12.4 says an event must render on its own, and strictly this lookup stretches that:
 * the alternative was adding a name field to six events in five modules, and a name copied into an
 * event is a name that will be out of date by the time anybody reads it. {@code user} is the
 * directory the whole application uses for exactly this question, and it is this module's declared
 * dependency in docs/20 §20.3 — so the name is asked for here, once, in one place.
 *
 * <p>A profile with no name yet renders as a dash. Writing a word instead would put a sentence in
 * Java that no translation would ever reach.
 */
@Component
@RequiredArgsConstructor
public class People {

    static final String UNNAMED = "—";

    private final UserFacade users;

    public String nameOf(UUID userId) {
        UserSummary summary = users.findUsers(Set.of(userId)).get(userId);
        String name = summary == null ? null : summary.displayName();
        return name == null || name.isBlank() ? UNNAMED : name;
    }
}
