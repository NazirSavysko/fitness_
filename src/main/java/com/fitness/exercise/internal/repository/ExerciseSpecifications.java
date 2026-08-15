package com.fitness.exercise.internal.repository;

import com.fitness.exercise.internal.domain.Difficulty;
import com.fitness.exercise.internal.domain.Equipment;
import com.fitness.exercise.internal.domain.Exercise;
import com.fitness.exercise.internal.domain.ExerciseCharacter;
import com.fitness.exercise.internal.domain.ExerciseFavorite;
import com.fitness.exercise.internal.domain.ExerciseTranslation;
import jakarta.persistence.criteria.JoinType;
import java.util.Collection;
import java.util.Locale;
import java.util.ArrayList;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

final class ExerciseSpecifications {

    private ExerciseSpecifications() {
    }

    static Specification<Exercise> visibleTo(UUID userId) {
        return (root, query, criteria) -> criteria.or(
                criteria.isFalse(root.get("custom")),
                criteria.equal(root.get("ownerUserId"), userId)
        );
    }

    static Specification<Exercise> notHidden() {
        return (root, query, criteria) -> criteria.isFalse(root.get("hidden"));
    }

    static Specification<Exercise> idEquals(UUID id) {
        return (root, query, criteria) -> criteria.equal(root.get("id"), id);
    }

    static Specification<Exercise> idsIn(Collection<UUID> ids) {
        return (root, query, criteria) -> root.get("id").in(ids);
    }

    static Specification<Exercise> ownedBy(UUID userId) {
        return (root, query, criteria) -> criteria.and(
                criteria.isTrue(root.get("custom")),
                criteria.equal(root.get("ownerUserId"), userId)
        );
    }

    static Specification<Exercise> commonOnly() {
        return (root, query, criteria) -> criteria.isFalse(root.get("custom"));
    }

    static Specification<Exercise> hasPrimaryMuscle(UUID muscleGroupId) {
        return (root, query, criteria) -> criteria.equal(root.get("primaryMuscle").get("id"), muscleGroupId);
    }

    static Specification<Exercise> hasAnyEquipment(Collection<UUID> equipmentIds) {
        return (root, query, criteria) -> {
            query.distinct(true);
            return root.<Exercise, Equipment>join("equipment", JoinType.INNER).get("id").in(equipmentIds);
        };
    }

    static Specification<Exercise> hasCharacter(ExerciseCharacter character) {
        return (root, query, criteria) -> criteria.equal(root.get("character"), character);
    }

    static Specification<Exercise> hasDifficulty(Difficulty difficulty) {
        return (root, query, criteria) -> criteria.equal(root.get("difficulty"), difficulty);
    }

    static Specification<Exercise> nameContains(String name, String languageTag) {
        var patterns = KeyboardLayoutVariants.of(name).stream()
                .map(ExerciseSpecifications::escapeLike)
                .map(value -> "%" + value + "%")
                .toList();
        return (root, query, criteria) -> {
            query.distinct(true);
            var translation = root.<Exercise, ExerciseTranslation>join("translations", JoinType.LEFT);
            var predicates = new ArrayList<jakarta.persistence.criteria.Predicate>(patterns.size() * 2);
            for (String pattern : patterns) {
                predicates.add(criteria.like(criteria.lower(root.get("name")), pattern, '\\'));
                predicates.add(criteria.and(
                        criteria.equal(criteria.lower(translation.get("id").get("languageTag")),
                                languageTag.toLowerCase(Locale.ROOT)),
                        criteria.like(criteria.lower(translation.get("name")), pattern, '\\')
                ));
            }
            return criteria.or(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    }

    static Specification<Exercise> favouritedBy(UUID userId) {
        return (root, query, criteria) -> {
            var subquery = query.subquery(Integer.class);
            var favourite = subquery.from(ExerciseFavorite.class);
            subquery.select(criteria.literal(1));
            subquery.where(
                    criteria.equal(favourite.get("id").get("userId"), userId),
                    criteria.equal(favourite.get("id").get("exerciseId"), root.get("id"))
            );
            return criteria.exists(subquery);
        };
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
