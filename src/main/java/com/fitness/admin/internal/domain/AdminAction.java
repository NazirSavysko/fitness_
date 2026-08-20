package com.fitness.admin.internal.domain;

/**
 * The administrative actions this module performs itself.
 *
 * <p>Not every action in the log: the catalogue and the reference data are administered by endpoints
 * in {@code exercise} and {@code user}, and those entries are recorded by
 * {@code AdminAuditInterceptor} under the request that produced them. What is here is what this
 * module does, and it is an enum so that {@link #requiresReason} can be an exhaustive switch —
 * adding an action without deciding whether it needs a reason does not compile.
 */
public enum AdminAction {

    BLOCK_ACCOUNT,
    UNBLOCK_ACCOUNT,
    GRANT_TRAINER_ROLE,
    REVOKE_TRAINER_ROLE,
    CANCEL_ACCOUNT_DELETION;

    /**
     * docs/13 §13.4: blocking without a reason is refused.
     *
     * <p>Only blocking. The reason ends up in the log and in what the blocked person reads at
     * login, and demanding one for lifting a block would be ceremony — the entry already says who
     * did it and when.
     */
    public boolean requiresReason() {
        return switch (this) {
            case BLOCK_ACCOUNT -> true;
            case UNBLOCK_ACCOUNT, GRANT_TRAINER_ROLE, REVOKE_TRAINER_ROLE, CANCEL_ACCOUNT_DELETION -> false;
        };
    }
}
