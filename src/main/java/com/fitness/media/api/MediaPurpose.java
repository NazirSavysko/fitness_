package com.fitness.media.api;

/**
 * What a file is for (docs/23 §23.7).
 *
 * <p>The purpose is the only thing that tells this module which limits apply and whether the file
 * ever expires — it is not a label, it is the rule. Every {@code switch} over it in this module is
 * exhaustive and has no {@code default}, so a fifth kind of file cannot be added without somebody
 * deciding its size limit and its retention.
 */
public enum MediaPurpose {

    PROFILE_PHOTO,
    EXERCISE_IMAGE,
    MESSAGE_IMAGE,
    /** The only kind that costs real money at scale, and the only kind that expires. */
    WORKOUT_VIDEO;

    public boolean isVideo() {
        return this == WORKOUT_VIDEO;
    }
}
