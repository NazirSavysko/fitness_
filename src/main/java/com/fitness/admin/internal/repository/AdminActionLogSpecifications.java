package com.fitness.admin.internal.repository;

import com.fitness.admin.internal.domain.AdminActionLog;
import com.fitness.admin.internal.service.AdminAuditQuery;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;

/**
 * How the log is filtered (docs/13 §13.3): by administrator, by action, by date, by subject.
 *
 * <p>Specifications rather than one query with a {@code :param IS NULL} guard per filter. A null
 * bound for a filter nobody used carries no type, and PostgreSQL answers
 * {@code could not determine data type of parameter} for the whole statement — so the log would be
 * unreadable unless every filter were supplied at once. A filter nobody asked for belongs nowhere
 * near the SQL.
 */
public final class AdminActionLogSpecifications {

    private AdminActionLogSpecifications() {
    }

    public static Specification<AdminActionLog> matching(AdminAuditQuery query) {
        List<Specification<AdminActionLog>> filters = new ArrayList<>();
        if (query.adminUserId() != null) {
            filters.add((root, criteriaQuery, criteria) ->
                    criteria.equal(root.get("adminUserId"), query.adminUserId()));
        }
        if (query.action() != null && !query.action().isBlank()) {
            filters.add((root, criteriaQuery, criteria) ->
                    criteria.equal(root.get("action"), query.action().strip()));
        }
        if (query.targetId() != null) {
            filters.add((root, criteriaQuery, criteria) ->
                    criteria.equal(root.get("targetId"), query.targetId()));
        }
        if (query.from() != null) {
            filters.add((root, criteriaQuery, criteria) ->
                    criteria.greaterThanOrEqualTo(root.get("createdAt"), query.from()));
        }
        if (query.to() != null) {
            filters.add((root, criteriaQuery, criteria) ->
                    criteria.lessThanOrEqualTo(root.get("createdAt"), query.to()));
        }

        Specification<AdminActionLog> combined = Specification.unrestricted();
        for (Specification<AdminActionLog> filter : filters) {
            combined = combined.and(filter);
        }
        return combined;
    }
}
