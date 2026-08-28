package com.fitness.user.internal.repository;

import com.fitness.user.internal.domain.UserProfile;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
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

    /**
     * People whose name contains this fragment, for the administration search of docs/13 §13.1.
     *
     * <p>Only identifiers leave. {@code admin} matches names by asking this module and then filters
     * accounts by the identifiers it gets back — which is what keeps the name search from becoming
     * a join across two schemas.
     */
    @Query("""
            SELECT profile.id
              FROM UserProfile profile
             WHERE LOWER(COALESCE(profile.firstName, '')) LIKE :fragment ESCAPE '!'
                OR LOWER(COALESCE(profile.lastName, '')) LIKE :fragment ESCAPE '!'
             ORDER BY profile.id ASC
            """)
    List<UUID> findIdsByNameFragment(@Param("fragment") String fragment, Pageable pageable);
}
