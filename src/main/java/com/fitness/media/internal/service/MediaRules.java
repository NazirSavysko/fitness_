package com.fitness.media.internal.service;

import com.fitness.configuration.properties.MediaProperties;
import com.fitness.media.api.MediaPurpose;
import com.fitness.media.api.MediaUploadRequest;
import java.time.Duration;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Every limit of docs/11 §11.3, read from configuration on each call.
 *
 * <p>Read on each call rather than captured once, so raising a limit is a restart at worst and never
 * a deployment. There is no constant in this class for anything an operator might want to change —
 * the only literals are the ones that define what a kind of file <em>is</em>.
 *
 * <p>The refusals are typed rather than boolean. "Too long" and "wrong format" are different things
 * to tell somebody who has just waited on a mobile upload, and a single {@code false} would collapse
 * them.
 */
@Component
@RequiredArgsConstructor
class MediaRules {

    private final MediaProperties limits;

    /** Empty when the request is acceptable. */
    Optional<Refusal> refuse(MediaUploadRequest request) {
        return switch (request.purpose()) {
            case WORKOUT_VIDEO -> refuseVideo(request);
            case PROFILE_PHOTO, EXERCISE_IMAGE, MESSAGE_IMAGE -> refuseImage(request);
        };
    }

    /**
     * docs/11 §11.3: only videos expire. A profile photograph that vanished after ninety days would
     * be a bug, not a saving.
     */
    @Nullable Duration retentionFor(MediaPurpose purpose) {
        return switch (purpose) {
            case WORKOUT_VIDEO -> limits.retention();
            case PROFILE_PHOTO, EXERCISE_IMAGE, MESSAGE_IMAGE -> null;
        };
    }

    Duration linkTtl() {
        return limits.linkTtl();
    }

    int maxDurationSec() {
        return limits.videoMaxDurationSec();
    }

    private Optional<Refusal> refuseVideo(MediaUploadRequest request) {
        if (!limits.normalisedVideoContentTypes().contains(request.contentType())) {
            return Optional.of(new Refusal(
                    Refusal.Kind.CONTENT_TYPE,
                    "A video must be one of " + limits.videoContentTypes()));
        }
        if (request.sizeBytes() <= 0 || request.sizeBytes() > limits.videoMaxSizeBytes()) {
            return Optional.of(new Refusal(
                    Refusal.Kind.SIZE, "A video may be at most " + limits.videoMaxSizeMb() + " MB"));
        }
        Integer duration = request.durationSec();
        if (duration == null || duration <= 0) {
            return Optional.of(new Refusal(
                    Refusal.Kind.DURATION, "A video upload must declare how long it is"));
        }
        if (duration > limits.videoMaxDurationSec()) {
            return Optional.of(new Refusal(
                    Refusal.Kind.DURATION,
                    "A video may be at most " + limits.videoMaxDurationSec() + " seconds long"));
        }
        return Optional.empty();
    }

    private Optional<Refusal> refuseImage(MediaUploadRequest request) {
        if (!limits.normalisedImageContentTypes().contains(request.contentType())) {
            return Optional.of(new Refusal(
                    Refusal.Kind.CONTENT_TYPE,
                    "An image must be one of " + limits.imageContentTypes()));
        }
        if (request.sizeBytes() <= 0 || request.sizeBytes() > limits.imageMaxSizeBytes()) {
            return Optional.of(new Refusal(
                    Refusal.Kind.SIZE, "An image may be at most " + limits.imageMaxSizeMb() + " MB"));
        }
        if (request.durationSec() != null) {
            return Optional.of(new Refusal(
                    Refusal.Kind.DURATION, "An image has no duration"));
        }
        return Optional.empty();
    }

    record Refusal(Kind kind, String detail) {

        enum Kind {
            CONTENT_TYPE,
            SIZE,
            DURATION
        }
    }
}
