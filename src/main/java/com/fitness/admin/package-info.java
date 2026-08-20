/**
 * Administration: accounts, blocking, reference data and the journal of what was done.
 *
 * <p>The only module allowed to read across several others at once (docs/20 §20.2) — and precisely
 * because of that, <strong>what it may not see matters more than what it may</strong>. Per docs/13
 * §13.2 an administrator does not read messages, does not watch videos, does not see personal
 * exercises, does not see programmes or workout history, and cannot act on behalf of anybody. There
 * is no impersonation here: no endpoint, no flag, no debug path. It is the most requested
 * administrative feature and it destroys every guarantee the rest of the system makes.
 *
 * <p>Everything it reads arrives through a facade, and everything it reads about content arrives as
 * a <em>number</em>. The account card says how many sessions somebody has recorded; there is no
 * shape in this module that could hold what they did.
 *
 * <p>It also owns almost no behaviour. Blocking is {@code auth}'s — this module calls it and lets
 * the events do the rest, and does not know that coaching relationships exist. The catalogue is
 * {@code exercise}'s and the specialisations are {@code user}'s, administered by endpoints in those
 * modules because docs/20 §20.3 rule 1 says a module owns its own tables. What is owned here is the
 * audit log, and {@code AdminAuditInterceptor} writes an entry for every mutating request under
 * {@code /api/*&#47;admin/**} whichever module happens to serve it.
 *
 * <p>Level 8 of docs/20 §20.3: it may call anything and nothing may call it. The facades beyond
 * {@code auth} and {@code user} appear below for counting methods only — the metrics page of
 * docs/13 §13.1 is aggregates, and an aggregate is answered by the module that owns the rows.
 */
@ApplicationModule(
        displayName = "Admin",
        allowedDependencies = {
                "auth::api",
                "auth::events",
                "coaching::api",
                "exercise::api",
                "media::api",
                "user::api",
                "workout::api",
                "shared::error", "shared::validation", "shared::web"
        }
)
@NullMarked
package com.fitness.admin;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
