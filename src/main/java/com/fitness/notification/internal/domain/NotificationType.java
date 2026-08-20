package com.fitness.notification.internal.domain;

/**
 * The table of docs/12 §12.1, one constant per row, plus one the administration module needs.
 *
 * <p>Every switch over this enum in the module is exhaustive and has no {@code default}. Adding a
 * constant here breaks the build in {@link NotificationRules} and in the template check until the
 * new type has been given a category and a text in every shipped language — which is the point: a
 * notification with no template is a stack trace in somebody's inbox.
 */
public enum NotificationType {

    /** docs/27 §27.10. The one email that goes to an address nobody has confirmed yet. */
    ACCOUNT_VERIFICATION,
    PASSWORD_RESET,
    ACCOUNT_BLOCKED,
    /** Sent when deletion is requested: docs/03 §3.2 gives thirty days, and this is the warning. */
    ACCOUNT_DELETION_SCHEDULED,
    /** docs/21 §21.2 item 4: a client is told their trainer has become unavailable. */
    TRAINER_UNAVAILABLE,

    COACHING_REQUEST_RECEIVED,
    COACHING_REQUEST_ACCEPTED,
    COACHING_REQUEST_DECLINED,
    COACHING_ENDED,
    PLAN_ASSIGNED,
    MESSAGE_RECEIVED,
    WORKOUT_COMMENTED,
    VIDEO_COMMENTED,
    VIDEO_EXPIRING,
    CLIENT_INACTIVE,
    /** docs/13 §13.1: the author of a proposed exercise is told what an administrator decided. */
    EXERCISE_SUBMISSION_REVIEWED
}
