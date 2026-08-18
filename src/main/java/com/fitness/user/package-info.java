@ApplicationModule(
        displayName = "User",
        allowedDependencies = {
                "auth::api", "auth::events", "shared::error", "shared::validation", "shared::web"
        }
)
@NullMarked
package com.fitness.user;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
