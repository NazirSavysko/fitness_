package com.fitness.admin.internal.service;

import com.fitness.admin.internal.domain.AdminActionLog;
import com.fitness.admin.internal.repository.AdminActionLogRepository;
import com.fitness.admin.internal.repository.AdminActionLogSpecifications;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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
        return entries.findAll(AdminActionLogSpecifications.matching(query), newestFirst(pageable))
                .map(AdminAuditQueryService::toEntry);
    }

    /** docs/13 §13.3 reads the journal newest first; the caller only chooses the page. */
    private static Pageable newestFirst(Pageable pageable) {
        return PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "createdAt", "id"));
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
