package com.fitness.notification.internal.domain;

import java.util.Set;

/**
 * What each type of notification carries into its template.
 *
 * <p>An exhaustive switch again, and for the same reason as {@link NotificationRules}: adding a type
 * without saying what it interpolates does not compile. The set is checked against the templates at
 * startup, so a template that reaches for a value nothing supplies is a failure to start rather
 * than a blank in an email.
 */
public final class NotificationPayload {

    /** Supplied for every notification, whatever the type. */
    public static final String RECIPIENT_NAME = "recipientName";
    public static final String APP_URL = "appUrl";

    public static final String EMAIL = "email";
    public static final String LINK = "link";
    public static final String REASON = "reason";
    public static final String DEADLINE = "deadline";
    public static final String OTHER_PARTY_NAME = "otherPartyName";
    public static final String MESSAGE = "message";
    public static final String OUTCOME = "outcome";
    public static final String PLAN_NAME = "planName";
    public static final String EXPIRES_ON = "expiresOn";
    public static final String LAST_WORKOUT_ON = "lastWorkoutOn";

    private static final Set<String> COMMON = Set.of(RECIPIENT_NAME, APP_URL);

    private NotificationPayload() {
    }

    /** Every key a template of this type may interpolate. */
    public static Set<String> keysOf(NotificationType type) {
        return switch (type) {
            case ACCOUNT_VERIFICATION, PASSWORD_RESET -> union(EMAIL, LINK);
            case ACCOUNT_BLOCKED -> union(REASON);
            case ACCOUNT_DELETION_SCHEDULED -> union(DEADLINE);
            case TRAINER_UNAVAILABLE -> union(OTHER_PARTY_NAME);
            case COACHING_REQUEST_RECEIVED -> union(OTHER_PARTY_NAME, MESSAGE);
            case COACHING_REQUEST_ACCEPTED, COACHING_ENDED -> union(OTHER_PARTY_NAME);
            case COACHING_REQUEST_DECLINED -> union(OTHER_PARTY_NAME, OUTCOME);
            case PLAN_ASSIGNED -> union(OTHER_PARTY_NAME, PLAN_NAME);
            case MESSAGE_RECEIVED, WORKOUT_COMMENTED, VIDEO_COMMENTED -> union(OTHER_PARTY_NAME);
            case VIDEO_EXPIRING -> union(EXPIRES_ON);
            case CLIENT_INACTIVE -> union(OTHER_PARTY_NAME, LAST_WORKOUT_ON);
            case EXERCISE_SUBMISSION_REVIEWED -> union(OUTCOME, REASON);
        };
    }

    private static Set<String> union(String... keys) {
        Set<String> all = new java.util.HashSet<>(COMMON);
        all.addAll(Set.of(keys));
        return Set.copyOf(all);
    }
}
