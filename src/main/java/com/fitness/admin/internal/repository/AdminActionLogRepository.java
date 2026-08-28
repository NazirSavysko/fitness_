package com.fitness.admin.internal.repository;

import com.fitness.admin.internal.domain.AdminActionLog;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Reading and appending. There is no delete method and no update method, and adding one would not
 * help: the database rejects both (docs/13 §13.3).
 *
 * <p>The filtered read is a {@link org.springframework.data.jpa.domain.Specification} — see
 * {@link AdminActionLogSpecifications}.
 */
public interface AdminActionLogRepository
        extends JpaRepository<AdminActionLog, UUID>, JpaSpecificationExecutor<AdminActionLog> {
}
