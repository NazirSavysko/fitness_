package com.fitness.user.internal.repository;

import com.fitness.user.internal.domain.UserProfile;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserProfileRepository extends JpaRepository<UserProfile, UUID> {

    @Modifying(flushAutomatically = true)
    @Query(value = """
            INSERT INTO user_data.user_profile
                (id, gender, created_at, updated_at, version)
            VALUES
                (:userId, 'UNSPECIFIED', :now, :now, 0)
            ON CONFLICT (id) DO NOTHING
            """, nativeQuery = true)
    int insertProvisioned(@Param("userId") UUID userId, @Param("now") Instant now);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from UserProfile profile where profile.id = :userId")
    int deleteOwnedProfile(@Param("userId") UUID userId);
}
