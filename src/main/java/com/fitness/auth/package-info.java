@ApplicationModule(
        displayName = "Authentication",
        allowedDependencies = {"shared :: error", "shared :: web"})
@NullMarked
package com.fitness.auth;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
