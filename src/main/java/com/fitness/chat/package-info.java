/**
 * Private messaging between a client and their trainer, and the trainer's comments on sessions and
 * videos.
 *
 * <p>Small by line count and narrow by design: docs/31 item 37 says a conversation exists only for
 * a real pair with a live collaboration. There is no contact list here, no user search, and no
 * endpoint that takes a recipient — you post to a conversation, and a conversation is something
 * {@code coaching} decided should exist.
 *
 * <p>Level 6 of docs/20 §20.3, so it may call {@code coaching} and {@code media} and nothing above.
 * Two things it needs live above it: whether a session belongs to a client, and whether an upload
 * finished. Both are declared here as ports in {@code spi} and satisfied from outside, which is how
 * the dependency keeps running downwards.
 *
 * <p>{@code user} appears in the list for one reason only, stated in the brief: turning sender
 * identifiers into display names, in one bulk call per page.
 */
@ApplicationModule(
        displayName = "Chat",
        allowedDependencies = {
                "auth::api", "auth::events",
                "coaching::api", "coaching::events",
                "exercise::api",
                "media::api",
                "user::api",
                "shared::error", "shared::validation"
        }
)
@NullMarked
package com.fitness.chat;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
