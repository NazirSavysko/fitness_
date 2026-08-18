@ApplicationModule(
        displayName = "Plan",
        allowedDependencies = {
                "auth::api", "auth::events", "coaching::api",
                "exercise::api", "exercise::spi",
                "shared::error", "shared::validation", "shared::web"
        }
)
@NullMarked
package com.fitness.plan;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
