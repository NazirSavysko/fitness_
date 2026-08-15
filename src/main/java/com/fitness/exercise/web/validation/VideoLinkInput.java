package com.fitness.exercise.web.validation;

import org.jspecify.annotations.Nullable;

public interface VideoLinkInput {

    @Nullable String url();

    @Nullable Integer startSeconds();
}
