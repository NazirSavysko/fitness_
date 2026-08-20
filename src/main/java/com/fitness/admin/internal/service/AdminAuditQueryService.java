package com.fitness.admin.internal.service;

import com.fitness.admin.internal.domain.AdminActionLog;
import com.fitness.admin.internal.repository.AdminActionLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reading the log.
 *
 * <p>Every administrator sees every entry, including the ones about each other (docs/13 §13.3).
 * There is no private administration: an action nobody else can see is an action nobody can
 * question.
 */
@Service
@RequiredArgsConstructor
public class AdminAuditQueryService {

    private final AdminActionLogRepository entries;

    @Transactional(readOnly = true)
    public Page<AdminAuditEntry> search(AdminAuditQuery query, Pageable pageable) {
        return entries.search(
                query.adminUserId(),
                query.action(),
                query.targetId(),
                query.from(),
                query.to(),
                pageable).map(AdminAuditQueryService::toEntry);
    }

    private static AdminAuditEntry toEntry(AdminActionLog entry) {
        return new AdminAuditEntry(
                entry.id(),
                entry.adminUserId(),
                entry.action(),
                entry.targetType(),
                entry.targetId(),
                entry.reason(),
                entry.ipAddress(),
                entry.createdAt());
    }
}
