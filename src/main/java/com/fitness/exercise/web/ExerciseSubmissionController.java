package com.fitness.exercise.web;

import com.fitness.shared.web.PageResponse;
import com.fitness.exercise.internal.service.SubmissionService;
import com.fitness.exercise.web.dto.ExerciseSubmissionResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/{version}")
@PreAuthorize("@exerciseWebAccess.emailVerified()")
@RequiredArgsConstructor
public class ExerciseSubmissionController {

    private final SubmissionService submissions;

    @PostMapping(path = "/exercises/{exerciseId}/submissions", version = "1")
    public ResponseEntity<ExerciseSubmissionResponse> submit(@PathVariable UUID exerciseId) {
        ExerciseSubmissionResponse created = ExerciseWebMapper.toSubmission(submissions.submit(exerciseId));
        return ResponseEntity.created(URI.create("/api/v1/me/exercise-submissions/" + created.id()))
                .eTag(ExerciseEtagSupport.fromVersion(created.version()))
                .body(created);
    }

    @GetMapping(path = "/me/exercise-submissions", version = "1")
    public PageResponse<ExerciseSubmissionResponse> mine(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return PageResponse.from(submissions.listMine(PageRequest.of(page, size))
                .map(ExerciseWebMapper::toSubmission));
    }

    @GetMapping(path = "/me/exercise-submissions/{submissionId}", version = "1")
    public ResponseEntity<ExerciseSubmissionResponse> mine(@PathVariable UUID submissionId) {
        ExerciseSubmissionResponse response = ExerciseWebMapper.toSubmission(submissions.getMine(submissionId));
        return ResponseEntity.ok()
                .eTag(ExerciseEtagSupport.fromVersion(response.version()))
                .body(response);
    }

    @PostMapping(path = "/me/exercise-submissions/{submissionId}/withdraw", version = "1")
    public ResponseEntity<ExerciseSubmissionResponse> withdraw(
            @PathVariable UUID submissionId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) @Nullable String ifMatch) {
        ExerciseSubmissionResponse response = ExerciseWebMapper.toSubmission(
                submissions.withdraw(submissionId, ExerciseEtagSupport.requireVersion(ifMatch))
        );
        return ResponseEntity.ok()
                .eTag(ExerciseEtagSupport.fromVersion(response.version()))
                .body(response);
    }
}
