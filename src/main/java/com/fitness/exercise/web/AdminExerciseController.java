package com.fitness.exercise.web;

import com.fitness.exercise.internal.service.ExerciseAdminService;
import com.fitness.exercise.internal.service.ExerciseCardView;
import com.fitness.exercise.web.dto.ExerciseCard;
import com.fitness.exercise.web.dto.ExerciseMutationRequest;
import com.fitness.exercise.web.dto.TranslationRequest;
import com.fitness.exercise.web.validation.OnCreate;
import com.fitness.exercise.web.validation.OnUpdate;
import jakarta.validation.Valid;
import jakarta.validation.groups.Default;
import java.net.URI;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/{version}/admin/exercises")
@PreAuthorize("hasRole('ADMIN') and @exerciseWebAccess.emailVerified()")
@RequiredArgsConstructor
public class AdminExerciseController {

    private final ExerciseAdminService admin;

    @GetMapping(path = "/{exerciseId}", version = "1")
    public ResponseEntity<ExerciseCard> card(@PathVariable UUID exerciseId, Locale locale) {
        return response(admin.getCommonCard(exerciseId, languageTag(locale)));
    }

    @PostMapping(version = "1")
    public ResponseEntity<ExerciseCard> create(
            @Validated({Default.class, OnCreate.class}) @RequestBody ExerciseMutationRequest request,
            Locale locale) {
        ExerciseCard created = ExerciseWebMapper.toCard(
                admin.createCommon(ExerciseWebMapper.toCreateCommand(request, languageTag(locale)))
        );
        return ResponseEntity.created(URI.create("/api/v1/admin/exercises/" + created.id()))
                .eTag(ExerciseEtagSupport.fromVersion(created.version()))
                .body(created);
    }

    @PutMapping(path = "/{exerciseId}", version = "1")
    public ResponseEntity<ExerciseCard> update(
            @PathVariable UUID exerciseId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) @Nullable String ifMatch,
            @Validated({Default.class, OnUpdate.class}) @RequestBody ExerciseMutationRequest request,
            Locale locale) {
        return response(admin.updateCommon(
                exerciseId,
                ExerciseWebMapper.toUpdateCommand(request),
                ExerciseEtagSupport.requireVersion(ifMatch),
                languageTag(locale)
        ));
    }

    @PostMapping(path = "/{exerciseId}/hide", version = "1")
    public ResponseEntity<ExerciseCard> hide(
            @PathVariable UUID exerciseId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) @Nullable String ifMatch,
            Locale locale) {
        return response(admin.hideCommon(
                exerciseId, ExerciseEtagSupport.requireVersion(ifMatch), languageTag(locale)));
    }

    @PostMapping(path = "/{exerciseId}/restore", version = "1")
    public ResponseEntity<ExerciseCard> restore(
            @PathVariable UUID exerciseId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) @Nullable String ifMatch,
            Locale locale) {
        return response(admin.restoreCommon(
                exerciseId, ExerciseEtagSupport.requireVersion(ifMatch), languageTag(locale)));
    }

    @DeleteMapping(path = "/{exerciseId}", version = "1")
    public ResponseEntity<Void> delete(
            @PathVariable UUID exerciseId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) @Nullable String ifMatch) {
        admin.deleteCommon(exerciseId, ExerciseEtagSupport.requireVersion(ifMatch));
        return ResponseEntity.noContent().build();
    }

    @PutMapping(path = "/{exerciseId}/translations", version = "1")
    public ResponseEntity<ExerciseCard> upsertTranslation(
            @PathVariable UUID exerciseId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) @Nullable String ifMatch,
            @Valid @RequestBody TranslationRequest request) {
        return response(admin.upsertTranslation(
                exerciseId,
                ExerciseWebMapper.toTranslationCommand(request),
                ExerciseEtagSupport.requireVersion(ifMatch)
        ));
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
