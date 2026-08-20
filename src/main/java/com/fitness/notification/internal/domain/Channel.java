package com.fitness.notification.internal.domain;

/**
 * docs/12 §12.3: in version 1 there is exactly one channel.
 *
 * <p>{@code PUSH} is listed because docs/23 §23.8 lists it and because the shape of the module has
 * to survive its arrival — but there is no push sender and no plugin registry waiting for one. When
 * the mobile client needs it, adding push is a second implementation of
 * {@code NotificationSender} and one more constant here.
 */
public enum Channel {
    EMAIL,
    PUSH
}
