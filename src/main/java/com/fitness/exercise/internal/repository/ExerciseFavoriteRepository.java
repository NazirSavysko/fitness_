package com.fitness.exercise.internal.repository;

import com.fitness.exercise.internal.domain.ExerciseFavorite;
import com.fitness.exercise.internal.domain.ExerciseFavoriteId;
import java.util.Collection;
import java.util.List;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ExerciseFavoriteRepository extends JpaRepository<ExerciseFavorite, ExerciseFavoriteId> {

    List<ExerciseFavorite> findAllByIdUserIdAndIdExerciseIdIn(UUID userId, Collection<UUID> exerciseIds);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            INSERT INTO exercise_data.exercise_favorite (user_id, exercise_id, created_at)
            VALUES (:userId, :exerciseId, :now)
            ON CONFLICT (user_id, exercise_id) DO NOTHING
            """, nativeQuery = true)
    int insertFavourite(
            @Param("userId") UUID userId,
            @Param("exerciseId") UUID exerciseId,
            @Param("now") Instant now
    );

    @Modifying(flushAutomatically = true)
    @Query("delete from ExerciseFavorite favourite where favourite.id = :id")
    int deleteFavourite(@Param("id") ExerciseFavoriteId id);

    /** A person's starred exercises are their own data and go with the account (docs/21 §21.1). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from ExerciseFavorite favourite where favourite.id.userId = :userId")
    int deleteAllOfUser(@Param("userId") UUID userId);
}
