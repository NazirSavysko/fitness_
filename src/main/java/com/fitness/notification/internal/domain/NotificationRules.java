package com.fitness.notification.internal.domain;

import java.time.Duration;
import java.util.EnumSet;
import java.util.Set;

/**
 * The two things about a type that are not a template: whether it can be switched off, and whether
 * it is one of the batched ones.
 *
 * <p>Both are exhaustive switches without a {@code default}, so a new constant in
 * {@link NotificationType} does not compile until somebody has decided what it is. A {@code default}
 * branch here would quietly make every future type optional, which is the wrong way round — a
 * security notification that can be switched off is a security notification that goes missing when
 * it matters.
 */
public final class NotificationRules {

    /** docs/12 §12.5: at most one email about new messages every quarter of an hour, batched. */
    public static final Duration MESSAGE_BATCH_WINDOW = Duration.ofMinutes(15);

    private NotificationRules() {
    }

    /**
     * docs/12 §12.1, the "Отключаемое: нет" rows, and §12.2: security and account-status
     * notifications cannot be switched off.
     */
    public static boolean isSecurity(NotificationType type) {
        return switch (type) {
            case ACCOUNT_VERIFICATION,
                 PASSWORD_RESET,
                 ACCOUNT_BLOCKED,
                 ACCOUNT_DELETION_SCHEDULED,
                 TRAINER_UNAVAILABLE -> true;
            case COACHING_REQUEST_RECEIVED,
                 COACHING_REQUEST_ACCEPTED,
                 COACHING_REQUEST_DECLINED,
                 COACHING_ENDED,
                 PLAN_ASSIGNED,
                 MESSAGE_RECEIVED,
                 WORKOUT_COMMENTED,
                 VIDEO_COMMENTED,
                 VIDEO_EXPIRING,
                 CLIENT_INACTIVE,
                 EXERCISE_SUBMISSION_REVIEWED -> false;
        };
    }

    public static boolean isOptional(NotificationType type) {
        return !isSecurity(type);
    }

    /** Every type a person may switch off individually, in the order docs/12 §12.1 lists them. */
    public static Set<NotificationType> optionalTypes() {
        EnumSet<NotificationType> optional = EnumSet.noneOf(NotificationType.class);
        for (NotificationType type : NotificationType.values()) {
            if (isOptional(type)) {
                optional.add(type);
            }
        }
        return optional;
    }

    /**
     * How long a type waits for company before it goes out.
     *
     * <p>Only chat has a window, and only because docs/12 §12.5 says so: a conversation produces one
     * email a quarter of an hour with everything that arrived in it, rather than one per line of
     * typing. Everything else leaves as soon as the queue reaches it — a password reset that waited
     * for a second password reset would be a broken product.
     */
    public static Duration batchWindow(NotificationType type) {
        return switch (type) {
            case MESSAGE_RECEIVED -> MESSAGE_BATCH_WINDOW;
            case ACCOUNT_VERIFICATION,
                 PASSWORD_RESET,
                 ACCOUNT_BLOCKED,
                 ACCOUNT_DELETION_SCHEDULED,
                 TRAINER_UNAVAILABLE,
                 COACHING_REQUEST_RECEIVED,
                 COACHING_REQUEST_ACCEPTED,
                 COACHING_REQUEST_DECLINED,
                 COACHING_ENDED,
                 PLAN_ASSIGNED,
                 WORKOUT_COMMENTED,
                 VIDEO_COMMENTED,
                 VIDEO_EXPIRING,
                 CLIENT_INACTIVE,
                 EXERCISE_SUBMISSION_REVIEWED -> Duration.ZERO;
        };
    }

    /**
     * Whether a digest may hold this type back.
     *
     * <p>A digest is a convenience over optional traffic (docs/12 §12.2). Delaying a verification
     * link or a block notice by up to a day to bundle it with a comment on a video would turn a
     * preference about volume into a preference about being locked out.
     */
    public static boolean mayBeDigested(NotificationType type) {
        return isOptional(type);
    }
}
