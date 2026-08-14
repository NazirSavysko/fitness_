package com.fitness.user.internal.repository;

import com.fitness.user.internal.domain.UserSettings;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserSettingsRepository extends JpaRepository<UserSettings, UUID> {

    @Modifying(flushAutomatically = true)
    @Query(value = """
            INSERT INTO user_data.user_settings
                (user_id, language, timezone, weight_unit, length_unit,
                 rest_timer_sound, rest_timer_vibrate, updated_at, version)
            VALUES
                (:userId, 'en', 'UTC', 'KG', 'CM', true, true, :now, 0)
            ON CONFLICT (user_id) DO NOTHING
            """, nativeQuery = true)
    int insertDefaults(@Param("userId") UUID userId, @Param("now") Instant now);
}
