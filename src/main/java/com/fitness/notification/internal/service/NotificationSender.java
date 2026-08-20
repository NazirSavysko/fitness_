package com.fitness.notification.internal.service;

import com.fitness.notification.internal.domain.Channel;
import com.fitness.notification.internal.template.RenderedMessage;

/**
 * One way of reaching somebody.
 *
 * <p>One interface, one implementation. docs/52 §6 is explicit that this is the entire abstraction
 * warranted today: adding push when the mobile client arrives is a second class implementing this
 * and a second constant in {@link Channel} — not a registry, not a strategy lookup, and not a
 * change to anything that decides <em>whether</em> to send.
 */
public interface NotificationSender {

    Channel channel();

    /**
     * Delivers the message, or throws.
     *
     * <p>Throwing is the contract: the queue counts the attempt, keeps the reason and comes back
     * later (docs/12 §12.4). A sender that swallows a failure and returns quietly turns five
     * retries into one silent loss.
     */
    void send(Recipient recipient, RenderedMessage message);
}
