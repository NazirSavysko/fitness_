package com.fitness.exercise.web.dto;

public record SubmissionReviewResponse(
        ExerciseSubmissionResponse submission,
        ExerciseCard exercise
) {
}
