package com.fitness.exercise.internal.service;

import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.exercise.internal.domain.Exercise;
import com.fitness.exercise.internal.repository.ExerciseStore;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.NotFoundException;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FavoriteService {

    private final CurrentUserProvider currentUsers;
    private final ExerciseStore store;
    private final Clock clock;

    @Transactional
    public void add(UUID exerciseId) {
        CurrentUser user = ExerciseAccessRules.requireVerified(currentUsers.requireCurrentUser());
        Exercise exercise = store.findUsableById(exerciseId, user.userId())
                .orElseThrow(FavoriteService::notFound);
        store.addFavourite(user.userId(), exercise, clock.instant());
    }

    @Transactional
    public void remove(UUID exerciseId) {
        CurrentUser user = ExerciseAccessRules.requireVerified(currentUsers.requireCurrentUser());
        store.removeFavourite(user.userId(), exerciseId);
    }

    private static NotFoundException notFound() {
        return new NotFoundException(ErrorCode.EXERCISE_NOT_FOUND, "Exercise was not found");
    }
}
