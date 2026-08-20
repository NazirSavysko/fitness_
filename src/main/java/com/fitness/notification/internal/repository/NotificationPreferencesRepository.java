package com.fitness.notification.internal.repository;

import com.fitness.notification.internal.domain.NotificationPreferences;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationPreferencesRepository
        extends JpaRepository<NotificationPreferences, UUID> {

    int deleteByUserId(UUID userId);
}
