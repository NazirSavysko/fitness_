package com.fitness.media.internal.service;

import com.fitness.configuration.properties.MediaProperties;
import java.util.List;

/** Shared fixtures for the media tests: the documented defaults, and a way to vary one at a time. */
final class MediaFixtures {

    static final List<String> VIDEO_TYPES = List.of("video/mp4", "video/quicktime", "video/webm");
    static final List<String> IMAGE_TYPES = List.of("image/jpeg", "image/png", "image/webp");

    private MediaFixtures() {
    }

    /** The values docs/11 §11.3 states, so a test that changes nothing is testing the documented product. */
    static MediaProperties defaults() {
        return new MediaProperties(
                60, 100, 3, 30, 90, 10, VIDEO_TYPES, IMAGE_TYPES, 7, 15, 24, 500);
    }

    static MediaProperties withVideoDurationSec(int seconds) {
        MediaProperties defaults = defaults();
        return new MediaProperties(
                seconds, defaults.videoMaxSizeMb(), defaults.videoPerWorkout(),
                defaults.videoPerMonth(), defaults.videoRetentionDays(), defaults.imageMaxSizeMb(),
                VIDEO_TYPES, IMAGE_TYPES, defaults.expiryWarningDays(), defaults.linkTtlMinutes(),
                defaults.abandonedUploadHours(), defaults.cleanupBatchSize());
    }

    static MediaProperties withVideoSizeMb(int megabytes) {
        MediaProperties defaults = defaults();
        return new MediaProperties(
                defaults.videoMaxDurationSec(), megabytes, defaults.videoPerWorkout(),
                defaults.videoPerMonth(), defaults.videoRetentionDays(), defaults.imageMaxSizeMb(),
                VIDEO_TYPES, IMAGE_TYPES, defaults.expiryWarningDays(), defaults.linkTtlMinutes(),
                defaults.abandonedUploadHours(), defaults.cleanupBatchSize());
    }

    static MediaProperties withRetentionDays(int days) {
        MediaProperties defaults = defaults();
        return new MediaProperties(
                defaults.videoMaxDurationSec(), defaults.videoMaxSizeMb(), defaults.videoPerWorkout(),
                defaults.videoPerMonth(), days, defaults.imageMaxSizeMb(),
                VIDEO_TYPES, IMAGE_TYPES, defaults.expiryWarningDays(), defaults.linkTtlMinutes(),
                defaults.abandonedUploadHours(), defaults.cleanupBatchSize());
    }

    static MediaProperties withVideoContentTypes(List<String> contentTypes) {
        MediaProperties defaults = defaults();
        return new MediaProperties(
                defaults.videoMaxDurationSec(), defaults.videoMaxSizeMb(), defaults.videoPerWorkout(),
                defaults.videoPerMonth(), defaults.videoRetentionDays(), defaults.imageMaxSizeMb(),
                contentTypes, IMAGE_TYPES, defaults.expiryWarningDays(), defaults.linkTtlMinutes(),
                defaults.abandonedUploadHours(), defaults.cleanupBatchSize());
    }

    static long megabytes(int count) {
        return (long) count * 1024 * 1024;
    }
}
