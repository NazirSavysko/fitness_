package com.fitness.notification.internal.repository;

import com.fitness.notification.internal.domain.Notification;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    /**
     * docs/12 §12.4. The unique index is what actually enforces this; the lookup only lets the
     * common case skip the insert instead of provoking a constraint violation on every republished
     * event.
     */
    Optional<Notification> findByIdempotencyKey(String idempotencyKey);
}
