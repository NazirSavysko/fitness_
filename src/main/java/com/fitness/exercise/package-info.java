@ApplicationModule(
        displayName = "Exercise",
        allowedDependencies = {
                "auth::api", "auth::events", "shared::error", "shared::validation", "shared::web"
        }
)
@NullMarked
package com.fitness.exercise;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
