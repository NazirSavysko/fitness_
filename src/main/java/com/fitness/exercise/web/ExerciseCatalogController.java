package com.fitness.exercise.web;

import com.fitness.shared.web.PageResponse;
import com.fitness.exercise.internal.domain.Difficulty;
import com.fitness.exercise.internal.domain.ExerciseCharacter;
import com.fitness.exercise.internal.service.ExerciseCatalogService;
import com.fitness.exercise.internal.service.ExerciseCardView;
import com.fitness.exercise.web.dto.ExerciseCard;
import com.fitness.exercise.web.dto.ExerciseMutationRequest;
import com.fitness.exercise.web.dto.ExerciseSearchRequest;
import com.fitness.exercise.web.validation.KnownEquipment;
import com.fitness.exercise.web.validation.KnownMuscleGroup;
import com.fitness.exercise.web.validation.OnCreate;
import com.fitness.exercise.web.validation.OnUpdate;
import com.fitness.shared.validation.NoDuplicateIds;
import jakarta.validation.groups.Default;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/{version}/exercises")
@RequiredArgsConstructor
public class ExerciseCatalogController {

    private final ExerciseCatalogService catalog;

    @GetMapping(version = "1")
    public PageResponse<com.fitness.exercise.web.dto.ExerciseListItem> search(
            @RequestParam(required = false) @Nullable @Size(max = 120) String query,
            @RequestParam(required = false) @Nullable @KnownMuscleGroup UUID muscleGroupId,
            @RequestParam(required = false) @Nullable @KnownEquipment @NoDuplicateIds List<UUID> equipmentIds,
            @RequestParam(required = false) @Nullable ExerciseCharacter character,
            @RequestParam(required = false) @Nullable Difficulty difficulty,
            @RequestParam(defaultValue = "false") boolean ownOnly,
            @RequestParam(defaultValue = "false") boolean favoritesOnly,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            Locale locale) {
        ExerciseSearchRequest request = new ExerciseSearchRequest(
                query,
                muscleGroupId,
                equipmentIds == null ? java.util.Set.of() : new LinkedHashSet<>(equipmentIds),
                character,
                difficulty,
                ownOnly,
                favoritesOnly,
                page,
                size
        );
        return PageResponse.from(catalog.search(
                ExerciseWebMapper.toSearchQuery(request, languageTag(locale)),
                PageRequest.of(page, size)
        ).map(ExerciseWebMapper::toListItem));
    }

    @GetMapping(path = "/{exerciseId}", version = "1")
    public ResponseEntity<ExerciseCard> card(@PathVariable UUID exerciseId, Locale locale) {
        return response(catalog.getCard(exerciseId, languageTag(locale)));
    }

    @PostMapping(version = "1")
    @PreAuthorize("@exerciseWebAccess.emailVerified()")
    public ResponseEntity<ExerciseCard> create(
            @Validated({Default.class, OnCreate.class}) @RequestBody ExerciseMutationRequest request,
            Locale locale) {
        ExerciseCard created = ExerciseWebMapper.toCard(
                catalog.createPersonal(ExerciseWebMapper.toCreateCommand(request, languageTag(locale)))
        );
        return ResponseEntity.created(URI.create("/api/v1/exercises/" + created.id()))
                .eTag(ExerciseEtagSupport.fromVersion(created.version()))
                .body(created);
    }

    @PutMapping(path = "/{exerciseId}", version = "1")
    @PreAuthorize("@exerciseWebAccess.emailVerified()")
    public ResponseEntity<ExerciseCard> update(
            @PathVariable UUID exerciseId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) @Nullable String ifMatch,
            @Validated({Default.class, OnUpdate.class}) @RequestBody ExerciseMutationRequest request,
            Locale locale) {
        return response(catalog.updatePersonal(
                exerciseId,
                ExerciseWebMapper.toUpdateCommand(request),
                ExerciseEtagSupport.requireVersion(ifMatch),
                languageTag(locale)
        ));
    }

    @PostMapping(path = "/{exerciseId}/hide", version = "1")
    @PreAuthorize("@exerciseWebAccess.emailVerified()")
    public ResponseEntity<ExerciseCard> hide(
            @PathVariable UUID exerciseId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) @Nullable String ifMatch,
            Locale locale) {
        return response(catalog.hidePersonal(
                exerciseId, ExerciseEtagSupport.requireVersion(ifMatch), languageTag(locale)));
    }

    @PostMapping(path = "/{exerciseId}/restore", version = "1")
    @PreAuthorize("@exerciseWebAccess.emailVerified()")
    public ResponseEntity<ExerciseCard> restore(
            @PathVariable UUID exerciseId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) @Nullable String ifMatch,
            Locale locale) {
        return response(catalog.restorePersonal(
                exerciseId, ExerciseEtagSupport.requireVersion(ifMatch), languageTag(locale)));
    }

    @DeleteMapping(path = "/{exerciseId}", version = "1")
    @PreAuthorize("@exerciseWebAccess.emailVerified()")
    public ResponseEntity<Void> delete(
            @PathVariable UUID exerciseId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) @Nullable String ifMatch) {
        catalog.deletePersonal(exerciseId, ExerciseEtagSupport.requireVersion(ifMatch));
        return ResponseEntity.noContent().build();
    }

    private static ResponseEntity<ExerciseCard> response(ExerciseCardView view) {
        ExerciseCard card = ExerciseWebMapper.toCard(view);
        return ResponseEntity.ok()
                .eTag(ExerciseEtagSupport.fromVersion(card.version()))
                .body(card);
    }

    private static String languageTag(Locale locale) {
        String tag = locale.toLanguageTag();
        return tag.isBlank() || tag.equals("und") ? "en" : tag;
    }
}
