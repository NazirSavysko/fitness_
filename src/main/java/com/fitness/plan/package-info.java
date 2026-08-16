@ApplicationModule(
        displayName = "Plan",
        allowedDependencies = {"auth::api", "coaching::api", "exercise::api", "shared::error", "shared::validation"}
)
@NullMarked
package com.fitness.plan;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
