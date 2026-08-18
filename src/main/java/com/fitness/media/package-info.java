/**
 * Files: profile photographs, exercise images, images in messages, and video of exercise execution.
 *
 * <p><strong>This module does not know what a trainer is.</strong> It checks one thing — is the
 * caller the owner of this file. Everything contextual ("may this trainer watch this client's
 * video?") is decided by the module that holds the context, before it ever calls here. docs/11 §11.5
 * gives the reason: if {@code media} asked {@code coaching} about access, the graph would close into
 * {@code coaching → user → media → coaching}.
 *
 * <p>That is also why there is no listener for {@code CoachingRelationEnded}. Reacting to it would
 * mean depending on {@code coaching}, and there is nothing to react to anyway: docs/21 §21.3 keeps
 * the client's videos until retention expires, and the trainer loses access because {@code workout}
 * stops authorising, not because anything here changed.
 *
 * <p>Level 1 of docs/20 §20.3 — below everything, dependent on nothing but the object store. It is
 * consumed the same way {@code coaching} is: the modules above declare their own narrow ports and
 * adapt {@link com.fitness.media.api.MediaFacade} to them.
 *
 * <p>The bytes never pass through this application. Uploads and downloads are pre-signed links
 * straight to storage, which on mobile data is the difference between working and not.
 */
@ApplicationModule(
        displayName = "Media",
        allowedDependencies = {"auth::api", "auth::events", "shared::error", "shared::validation"}
)
@NullMarked
package com.fitness.media;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
