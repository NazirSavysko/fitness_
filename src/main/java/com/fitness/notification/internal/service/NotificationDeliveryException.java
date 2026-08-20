package com.fitness.notification.internal.service;

/**
 * A send failed. Carries the reason a delivery row will keep, which is the whole value of it: an
 * undelivered notification with no explanation is a support ticket with nothing to go on.
 */
public class NotificationDeliveryException extends RuntimeException {

    public NotificationDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }
}
