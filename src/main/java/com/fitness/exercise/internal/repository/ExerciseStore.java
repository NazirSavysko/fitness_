package com.fitness.exercise.internal.repository;

import com.fitness.exercise.internal.domain.Exercise;
import com.fitness.exercise.internal.domain.ExerciseFavoriteId;
import com.fitness.exercise.internal.service.ExerciseSearchQuery;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ExerciseStore {

    private final ExerciseRepository exerciseRepository;
    private final ExerciseFavoriteRepository favoriteRepository;

    public Page<Exercise> search(UUID userId, ExerciseSearchQuery query, Pageable pageable) {
        Specification<Exercise> scope = ExerciseSpecifications.visibleTo(userId)
                .and(ExerciseSpecifications.notHidden());

        if (query.name() != null && !query.name().isBlank()) {
            scope = scope.and(ExerciseSpecifications.nameContains(query.name(), query.languageTag()));
        }
        if (query.primaryMuscleGroupId() != null) {
            scope = scope.and(ExerciseSpecifications.hasPrimaryMuscle(query.primaryMuscleGroupId()));
        }
        if (query.equipmentIds() != null && !query.equipmentIds().isEmpty()) {
            scope = scope.and(ExerciseSpecifications.hasAnyEquipment(query.equipmentIds()));
        }
        if (query.character() != null) {
            scope = scope.and(ExerciseSpecifications.hasCharacter(query.character()));
        }
        if (query.difficulty() != null) {
            scope = scope.and(ExerciseSpecifications.hasDifficulty(query.difficulty()));
        }
        if (query.ownOnly()) {
            scope = scope.and(ExerciseSpecifications.ownedBy(userId));
        }
        if (query.favoritesOnly()) {
            scope = scope.and(ExerciseSpecifications.favouritedBy(userId));
        }

        int size = Math.max(1, Math.min(pageable.getPageSize(), 100));
        // Extension point for performed/popularity ranks once their owning modules expose projections.
        Sort stableCatalogSort = Sort.by("custom").ascending()
                .and(Sort.by("name").ascending())
                .and(Sort.by("id").ascending());
        return exerciseRepository.findAll(
                scope,
                PageRequest.of(Math.max(pageable.getPageNumber(), 0), size, stableCatalogSort)
        );
    }

    /** Exact-card visibility includes hidden common and the requester's hidden personal exercises. */
    public Optional<Exercise> findVisibleById(UUID exerciseId, UUID userId) {
        return exerciseRepository.findOne(
                ExerciseSpecifications.idEquals(exerciseId)
                        .and(ExerciseSpecifications.visibleTo(userId))
        );
    }

    /** Facade-only raw lookup for rendering already-stored references, including hidden records. */
    public Optional<Exercise> findByIdForReference(UUID exerciseId) {
        return exerciseRepository.findById(exerciseId);
    }

    /** Facade-only raw bulk lookup; usability must be checked separately when selecting an exercise. */
    public List<Exercise> findAllByIdsForReference(Collection<UUID> exerciseIds) {
        return exerciseIds.isEmpty() ? List.of() : exerciseRepository.findAllById(exerciseIds);
    }

    public List<Exercise> findAllVisibleByIds(Collection<UUID> exerciseIds, UUID userId) {
        if (exerciseIds.isEmpty()) {
            return List.of();
        }
        return exerciseRepository.findAll(
                ExerciseSpecifications.idsIn(exerciseIds)
                        .and(ExerciseSpecifications.visibleTo(userId))
        );
    }

    public List<Exercise> findAllUsableByIds(Collection<UUID> exerciseIds, UUID userId) {
        if (exerciseIds.isEmpty()) {
            return List.of();
        }
        return exerciseRepository.findAll(
                ExerciseSpecifications.idsIn(exerciseIds)
                        .and(ExerciseSpecifications.visibleTo(userId))
                        .and(ExerciseSpecifications.notHidden())
        );
    }

    public List<Exercise> findAllUsableCommonByIds(Collection<UUID> exerciseIds) {
        if (exerciseIds.isEmpty()) {
            return List.of();
        }
        return exerciseRepository.findAll(
                ExerciseSpecifications.idsIn(exerciseIds)
                        .and(ExerciseSpecifications.commonOnly())
                        .and(ExerciseSpecifications.notHidden())
        );
    }

    public Optional<Exercise> findUsableById(UUID exerciseId, UUID userId) {
        return exerciseRepository.findOne(
                ExerciseSpecifications.idEquals(exerciseId)
                        .and(ExerciseSpecifications.visibleTo(userId))
                        .and(ExerciseSpecifications.notHidden())
        );
    }

    public Optional<Exercise> findOwnedById(UUID exerciseId, UUID ownerUserId) {
        return exerciseRepository.findOne(
                ExerciseSpecifications.idEquals(exerciseId)
                        .and(ExerciseSpecifications.ownedBy(ownerUserId))
        );
    }

    public Optional<Exercise> findCommonById(UUID exerciseId) {
        return exerciseRepository.findOne(
                ExerciseSpecifications.idEquals(exerciseId)
                        .and(ExerciseSpecifications.commonOnly())
        );
    }

    public Optional<Exercise> findByExternalId(String externalId) {
        return exerciseRepository.findByExternalId(externalId);
    }

    public Exercise save(Exercise exercise) {
        return exerciseRepository.save(exercise);
    }

    public Exercise saveAndFlush(Exercise exercise) {
        return exerciseRepository.saveAndFlush(exercise);
    }

    public void delete(Exercise exercise) {
        exerciseRepository.delete(exercise);
        exerciseRepository.flush();
    }

    /** How many visible common exercises the catalogue holds (docs/13 §13.1). */
    public long countCommon() {
        return exerciseRepository.countByCustomFalseAndHiddenFalse();
    }

    public long countImported() {
        return exerciseRepository.countByExternalIdIsNotNull();
    }

    public boolean hasInboundAlternativeReference(UUID exerciseId) {
        return exerciseRepository.hasInboundAlternativeReference(exerciseId);
    }

    public boolean isFavourite(UUID userId, UUID exerciseId) {
        return favoriteRepository.existsById(new ExerciseFavoriteId(userId, exerciseId));
    }

    public Set<UUID> favouriteIds(UUID userId, Collection<UUID> exerciseIds) {
        if (exerciseIds.isEmpty()) {
            return Set.of();
        }
        Set<UUID> ids = new LinkedHashSet<>();
        favoriteRepository.findAllByIdUserIdAndIdExerciseIdIn(userId, exerciseIds)
                .forEach(favourite -> ids.add(favourite.getId().exerciseId()));
        return Set.copyOf(ids);
    }

    public void addFavourite(UUID userId, Exercise exercise, Instant now) {
        favoriteRepository.insertFavourite(userId, exercise.getId(), now);
    }

    public void removeFavourite(UUID userId, UUID exerciseId) {
        favoriteRepository.deleteFavourite(new ExerciseFavoriteId(userId, exerciseId));
    }

    /** Account deletion, docs/21 §21.1: this person's starred exercises are their own data. */
    public int deleteFavouritesOf(UUID userId) {
        return favoriteRepository.deleteAllOfUser(userId);
    }

    public List<UUID> findCustomIdsOwnedBy(UUID ownerUserId) {
        return exerciseRepository.findCustomIdsOwnedBy(ownerUserId);
    }
}
