package com.fitness.notification.internal.repository;

import com.fitness.notification.internal.domain.NotificationSetting;
import com.fitness.notification.internal.domain.NotificationSettingId;
import com.fitness.notification.internal.domain.NotificationType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationSettingRepository
        extends JpaRepository<NotificationSetting, NotificationSettingId> {

    List<NotificationSetting> findByUserId(UUID userId);

    Optional<NotificationSetting> findByUserIdAndType(UUID userId, NotificationType type);

    int deleteByUserId(UUID userId);
}
