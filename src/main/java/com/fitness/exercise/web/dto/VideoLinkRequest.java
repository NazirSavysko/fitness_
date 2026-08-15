package com.fitness.exercise.web.dto;

import com.fitness.exercise.web.validation.InstructionalVideoUrl;
import com.fitness.exercise.web.validation.StartOffsetWithinVideo;
import com.fitness.exercise.web.validation.VideoLinkInput;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

@StartOffsetWithinVideo
public record VideoLinkRequest(
        @NotBlank @Size(max = 2048) @InstructionalVideoUrl String url,
        @Nullable @Min(0) Integer startSeconds,
        @Nullable @Size(max = 120) String title
) implements VideoLinkInput {
}
