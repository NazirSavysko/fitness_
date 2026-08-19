@ApplicationModule(
        displayName = "Workout",
        allowedDependencies = {
                "auth::api", "auth::events", "coaching::api",
                "exercise::api", "exercise::spi",
                "chat::spi",
                "media::api",
                "plan::api", "plan::spi",
                "shared::error", "shared::validation", "shared::web"
        }
)
@NullMarked
package com.fitness.workout;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
