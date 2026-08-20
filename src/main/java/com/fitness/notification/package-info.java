/**
 * Email that follows from things other modules have already done.
 *
 * <p><strong>Nothing calls this module.</strong> It appears in no other module's dependency list and
 * exposes no facade — every message here starts as an event somebody published and forgot about
 * (docs/20 §20.3 rule 6). That is why it sits at level 4 while {@code chat} and {@code coaching},
 * which are the reason most of these emails exist, sit above it: they do not send, they announce.
 *
 * <p><strong>It contains no business logic</strong> (docs/12 §12.4). There is no query here asking
 * whether a collaboration is live or when somebody last trained, and there is no rule deciding that
 * a message is due. An event arrives carrying what it means; this module works out whether the
 * recipient wants it, renders it in their language and puts it in a queue.
 *
 * <p>{@code user} is its one dependency of substance, for the three things about a recipient it
 * cannot know: which language they read, who they are by name, and what they have switched off.
 * {@code auth} supplies the address and the account's status, because an email to a deleted account
 * is at best pointless and at worst a disclosure.
 */
@ApplicationModule(
        displayName = "Notification",
        allowedDependencies = {
                "auth::api", "auth::events",
                "chat::events",
                "coaching::api", "coaching::events",
                "exercise::events",
                "media::api", "media::events",
                "plan::events",
                "user::api",
                "workout::events",
                "shared::error", "shared::validation", "shared::web"
        }
)
@NullMarked
package com.fitness.notification;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
