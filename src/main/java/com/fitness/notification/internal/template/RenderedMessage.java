package com.fitness.notification.internal.template;

import java.util.Objects;

/**
 * One message, ready to hand to a sender: a subject, a plain-text body and an HTML body of the same
 * thing.
 *
 * <p>Both bodies, always. docs/12 §12.5 allows text and links and nothing else, and a mail client
 * that will not render HTML — or a person who has turned it off — should still get the sentence and
 * the link rather than an empty message.
 */
public record RenderedMessage(String subject, String text, String html) {

    public RenderedMessage {
        Objects.requireNonNull(subject, "subject");
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(html, "html");
    }
}
