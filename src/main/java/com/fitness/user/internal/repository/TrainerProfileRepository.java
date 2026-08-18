package com.fitness.user.internal.repository;

import com.fitness.user.internal.domain.TrainerProfile;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TrainerProfileRepository extends JpaRepository<TrainerProfile, UUID> {

    /**
     * The trainer directory of docs/09 §9.1: how a client finds somebody to ask.
     *
     * <p>Joined against the profile because a directory without names is unusable, and ordered by
     * name so paging is stable — an unordered page repeats and skips rows as soon as anything is
     * written. The identifier breaks ties, since names are optional and duplicated.
     *
     * <p>{@code acceptingClients} defaults to filtering the directory down to trainers who are open
     * to requests: docs/03 §3.4 says a trainer with the switch off is not shown in search, and
     * docs/09 §9.3 refuses a request to them anyway.
     */
    @Query("""
            SELECT trainer.userId
              FROM TrainerProfile trainer
              JOIN UserProfile profile ON profile.id = trainer.userId
             WHERE (:acceptingOnly = FALSE OR trainer.acceptingClients = TRUE)
               AND (:nameFragment IS NULL
                    OR LOWER(COALESCE(profile.firstName, '')) LIKE :nameFragment ESCAPE '!'
                    OR LOWER(COALESCE(profile.lastName, '')) LIKE :nameFragment ESCAPE '!')
               AND (:specializationIds IS NULL OR EXISTS (
                       SELECT 1 FROM TrainerProfile owner
                         JOIN owner.specializations specialization
                        WHERE owner.userId = trainer.userId
                          AND specialization.id IN :specializationIds))
             ORDER BY profile.lastName ASC, profile.firstName ASC, trainer.userId ASC
            """)
    Page<UUID> searchIds(
            @Param("acceptingOnly") boolean acceptingOnly,
            @Param("nameFragment") @Nullable String nameFragment,
            @Param("specializationIds") @Nullable Collection<UUID> specializationIds,
            Pageable pageable);

    /**
     * The page's trainers with their specialisations already attached.
     *
     * <p>Two steps rather than one because the collection is a {@code @ManyToMany}: fetching it in the
     * same query as the page would make the database return one row per specialisation and leave
     * Hibernate to paginate the result in memory. Paging the identifiers first and fetching by those
     * identifiers keeps the query count flat however many trainers a page holds.
     */
    @Query("""
            SELECT DISTINCT trainer
              FROM TrainerProfile trainer
              LEFT JOIN FETCH trainer.specializations
             WHERE trainer.userId IN :userIds
            """)
    List<TrainerProfile> findAllWithSpecializations(@Param("userIds") Collection<UUID> userIds);
}
