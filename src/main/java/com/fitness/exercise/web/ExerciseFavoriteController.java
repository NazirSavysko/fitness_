package com.fitness.exercise.web;

import com.fitness.exercise.internal.service.FavoriteService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/{version}/exercises/{exerciseId}/favorite")
@PreAuthorize("@exerciseWebAccess.emailVerified()")
@RequiredArgsConstructor
public class ExerciseFavoriteController {

    private final FavoriteService favorites;

    @PutMapping(version = "1")
    public ResponseEntity<Void> add(@PathVariable UUID exerciseId) {
        favorites.add(exerciseId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping(version = "1")
    public ResponseEntity<Void> remove(@PathVariable UUID exerciseId) {
        favorites.remove(exerciseId);
        return ResponseEntity.noContent().build();
    }
}
