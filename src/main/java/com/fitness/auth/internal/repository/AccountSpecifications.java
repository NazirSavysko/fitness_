package com.fitness.auth.internal.repository;

import com.fitness.auth.api.AccountQuery;
import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.internal.domain.Account;
import com.fitness.auth.internal.domain.AccountStatus;
import com.fitness.auth.internal.domain.AuthSession;
import jakarta.persistence.criteria.Subquery;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/**
 * The filters of the administration account list (docs/13 §13.1), one predicate each.
 *
 * <p>Built as specifications rather than as one query with six {@code :param IS NULL} guards, and
 * that is not a matter of taste. A parameter bound as null carries no type, and PostgreSQL then
 * refuses the whole statement — {@code operator does not exist: citext ~~ bytea} for the address,
 * {@code could not determine data type} for the dates. A filter nobody asked for should not appear
 * in the SQL at all, which is exactly what a specification does.
 *
 * <p>Same approach as {@code ExerciseSpecifications}, for the same reason.
 */
public final class AccountSpecifications {

    private AccountSpecifications() {
    }

    /**
     * The filters that were actually asked for, and no others.
     *
     * <p>An absent filter contributes no predicate, so it never reaches the SQL.
     */
    public static Specification<Account> matching(AccountQuery query) {
        List<Specification<Account>> filters = new ArrayList<>();

        // The address and the name are alternatives, not additional conditions: one search box
        // matches either half. `user` resolved the name half to identifiers before it got here.
        String fragment = query.emailFragment();
        Set<UUID> byName = query.userIds();
        if (fragment != null && byName != null) {
            filters.add(emailContains(fragment).or(idIn(byName)));
        } else if (fragment != null) {
            filters.add(emailContains(fragment));
        } else if (byName != null) {
            filters.add(idIn(byName));
        }

        if (query.status() != null) {
            filters.add(hasStatus(AccountStatus.valueOf(query.status().name())));
        }
        if (query.role() != null) {
            filters.add(hasRole(query.role()));
        }
        if (query.registeredFrom() != null) {
            filters.add(registeredFrom(query.registeredFrom()));
        }
        if (query.registeredTo() != null) {
            filters.add(registeredTo(query.registeredTo()));
        }
        if (query.activeSince() != null) {
            filters.add(activeSince(query.activeSince()));
        }

        Specification<Account> combined = Specification.unrestricted();
        for (Specification<Account> filter : filters) {
            combined = combined.and(filter);
        }
        return combined;
    }

    /**
     * The address contains this text.
     *
     * <p>The column is {@code citext}, so the match is already case-insensitive. The wildcards a
     * person can type are escaped: somebody searching for {@code %} is searching for a per-cent
     * sign, not for everybody.
     */
    static Specification<Account> emailContains(String fragment) {
        String pattern = likePattern(fragment);
        return (root, query, criteria) -> criteria.like(root.get("email"), pattern, '!');
    }

    /**
     * A contains-match on what somebody typed, with the wildcards escaped.
     *
     * <p>Unescaped, a search for {@code %} matches every account in the database. A person typing a
     * per-cent sign means a per-cent sign.
     */
    static String likePattern(String fragment) {
        return "%" + fragment.strip()
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_") + "%";
    }

    /** The name search, arriving from {@code admin} as identifiers {@code user} resolved. */
    static Specification<Account> idIn(Collection<UUID> userIds) {
        return (root, query, criteria) -> root.get("id").in(userIds);
    }

    static Specification<Account> hasStatus(AccountStatus status) {
        return (root, query, criteria) -> criteria.equal(root.get("status"), status);
    }

    static Specification<Account> hasRole(ApplicationRole role) {
        return (root, query, criteria) -> criteria.isMember(role, root.get("roles"));
    }

    static Specification<Account> registeredFrom(Instant from) {
        return (root, query, criteria) -> criteria.greaterThanOrEqualTo(root.get("createdAt"), from);
    }

    static Specification<Account> registeredTo(Instant to) {
        return (root, query, criteria) -> criteria.lessThanOrEqualTo(root.get("createdAt"), to);
    }

    /**
     * Has signed in since this moment — the "activity" of docs/13 §13.1.
     *
     * <p>A session row is created on every login, so the newest one is the last sign-in.
     */
    static Specification<Account> activeSince(Instant since) {
        return (root, query, criteria) -> {
            Subquery<UUID> sessions = query.subquery(UUID.class);
            var session = sessions.from(AuthSession.class);
            sessions.select(session.get("accountId"))
                    .where(criteria.and(
                            criteria.equal(session.get("accountId"), root.get("id")),
                            criteria.greaterThanOrEqualTo(session.get("createdAt"), since)));
            return criteria.exists(sessions);
        };
    }
}
