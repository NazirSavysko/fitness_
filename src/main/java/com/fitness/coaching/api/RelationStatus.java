package com.fitness.coaching.api;

/**
 * docs/14 §14.2. Eight states; the transitions between them are the whole module.
 *
 * <p>Four of them are terminal. A new collaboration between the same two people is a new row, never
 * a resurrection of an old one — otherwise the history of who worked with whom, and when, stops
 * being trustworthy.
 */
public enum RelationStatus {

    /** The client asked; the trainer has not answered. */
    PENDING_TRAINER,
    /** The trainer invited; the client has not answered. */
    PENDING_CLIENT,
    ACTIVE,
    /** One party is blocked. Not access: the trainer sees nothing while it lasts (docs/14 §14.2). */
    SUSPENDED,
    DECLINED,
    CANCELLED,
    EXPIRED,
    ENDED;

    /** docs/14 §14.2: the access check is true for {@code ACTIVE} and for nothing else. */
    public boolean grantsAccess() {
        return switch (this) {
            case ACTIVE -> true;
            case PENDING_TRAINER, PENDING_CLIENT, SUSPENDED, DECLINED, CANCELLED, EXPIRED, ENDED -> false;
        };
    }

    /** Whether the relationship occupies the client's single active slot (docs/31 item 12). */
    public boolean occupiesClientSlot() {
        return switch (this) {
            case ACTIVE, SUSPENDED -> true;
            case PENDING_TRAINER, PENDING_CLIENT, DECLINED, CANCELLED, EXPIRED, ENDED -> false;
        };
    }

    public boolean awaitingAnswer() {
        return switch (this) {
            case PENDING_TRAINER, PENDING_CLIENT -> true;
            case ACTIVE, SUSPENDED, DECLINED, CANCELLED, EXPIRED, ENDED -> false;
        };
    }

    public boolean terminal() {
        return switch (this) {
            case DECLINED, CANCELLED, EXPIRED, ENDED -> true;
            case PENDING_TRAINER, PENDING_CLIENT, ACTIVE, SUSPENDED -> false;
        };
    }
}
