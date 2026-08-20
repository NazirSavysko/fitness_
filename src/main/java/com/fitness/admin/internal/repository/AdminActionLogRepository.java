package com.fitness.admin.internal.repository;

import com.fitness.admin.internal.domain.AdminActionLog;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Reading and appending. There is no delete method and no update method, and adding one would not
 * help: the database rejects both (docs/13 §13.3).
 */
public interface AdminActionLogRepository extends JpaRepository<AdminActionLog, UUID> {

    /**
     * The log as docs/13 §13.3 says it is read: by administrator, by action, by date, by subject.
     * Every filter optional, newest first, always a page.
     */
    @Query("""
            SELECT entry
              FROM AdminActionLog entry
             WHERE (:adminUserId IS NULL OR entry.adminUserId = :adminUserId)
               AND (:action IS NULL OR entry.action = :action)
               AND (:targetId IS NULL OR entry.targetId = :targetId)
               AND (:from IS NULL OR entry.createdAt >= :from)
               AND (:to IS NULL OR entry.createdAt <= :to)
             ORDER BY entry.createdAt DESC, entry.id DESC
            """)
    Page<AdminActionLog> search(
            @Param("adminUserId") @Nullable UUID adminUserId,
            @Param("action") @Nullable String action,
            @Param("targetId") @Nullable UUID targetId,
            @Param("from") @Nullable Instant from,
            @Param("to") @Nullable Instant to,
            Pageable pageable);
}
