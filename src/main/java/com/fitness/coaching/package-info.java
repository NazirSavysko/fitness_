/**
 * The relationship between a trainer and a client.
 *
 * <p>Small by line count, large by consequence: almost every authorisation decision above level 3
 * asks this module one question, and an answer that is wrong or late means a trainer still reading
 * a client's data after the collaboration ended.
 *
 * <p>It depends on {@code user} and nothing else. It publishes events and forgets them — calling
 * {@code plan}, {@code workout}, {@code chat} or {@code notification} from here would invert the
 * dependency order of docs/20 §20.3.
 */
@ApplicationModule(
        displayName = "Coaching",
        allowedDependencies = {
                "auth::api", "auth::events", "user::api",
                "shared::error", "shared::validation", "shared::web"
        }
)
@NullMarked
package com.fitness.coaching;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
