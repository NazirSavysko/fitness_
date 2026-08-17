package com.fitness.exercise.web;

import com.fitness.shared.web.PageResponse;
import com.fitness.exercise.internal.service.ExerciseAdminService;
import com.fitness.exercise.internal.service.SubmissionReviewDecision;
import com.fitness.exercise.internal.service.SubmissionReviewView;
import com.fitness.exercise.web.dto.ExerciseSubmissionResponse;
import com.fitness.exercise.web.dto.RejectSubmissionRequest;
import com.fitness.exercise.web.dto.SubmissionReviewResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/{version}/admin/exercise-submissions")
@PreAuthorize("hasRole('ADMIN') and @exerciseWebAccess.emailVerified()")
@RequiredArgsConstructor
public class AdminExerciseSubmissionController {

    private final ExerciseAdminService admin;

    @GetMapping(version = "1")
    public PageResponse<ExerciseSubmissionResponse> pending(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return PageResponse.from(admin.listPending(PageRequest.of(page, size))
                .map(ExerciseWebMapper::toSubmission));
    }

    @GetMapping(path = "/{submissionId}", version = "1")
    public ResponseEntity<SubmissionReviewResponse> reviewData(
            @PathVariable UUID submissionId,
            Locale locale) {
        SubmissionReviewView view = admin.getSubmittedExercise(submissionId, languageTag(locale));
        SubmissionReviewResponse response = new SubmissionReviewResponse(
                ExerciseWebMapper.toSubmission(view.submission()),
                ExerciseWebMapper.toCard(view.exercise())
        );
        return ResponseEntity.ok()
                .eTag(ExerciseEtagSupport.fromVersion(response.submission().version()))
                .body(response);
    }

    @PostMapping(path = "/{submissionId}/accept", version = "1")
    public ResponseEntity<ExerciseSubmissionResponse> accept(
            @PathVariable UUID submissionId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) @Nullable String ifMatch) {
        return reviewed(admin.review(
                submissionId,
                new SubmissionReviewDecision.Accepted(),
                ExerciseEtagSupport.requireVersion(ifMatch)
        ));
    }

    @PostMapping(path = "/{submissionId}/reject", version = "1")
    public ResponseEntity<ExerciseSubmissionResponse> reject(
            @PathVariable UUID submissionId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) @Nullable String ifMatch,
            @Valid @RequestBody RejectSubmissionRequest request) {
        return reviewed(admin.review(
                submissionId,
                new SubmissionReviewDecision.Rejected(request.reason()),
                ExerciseEtagSupport.requireVersion(ifMatch)
        ));
    }

    private static ResponseEntity<ExerciseSubmissionResponse> reviewed(
            com.fitness.exercise.internal.service.SubmissionView view) {
        ExerciseSubmissionResponse response = ExerciseWebMapper.toSubmission(view);
        return ResponseEntity.ok()
                .eTag(ExerciseEtagSupport.fromVersion(response.version()))
                .body(response);
    }

    private static String languageTag(Locale locale) {
        String tag = locale.toLanguageTag();
        return tag.isBlank() || tag.equals("und") ? "en" : tag;
    }
}
