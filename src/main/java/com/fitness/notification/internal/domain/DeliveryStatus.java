package com.fitness.notification.internal.domain;

/** docs/23 §23.8. A delivery is waiting, gone, or given up on after the last attempt. */
public enum DeliveryStatus {
    QUEUED,
    SENT,
    FAILED
}
