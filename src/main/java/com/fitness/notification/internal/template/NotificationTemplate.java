package com.fitness.notification.internal.template;

import java.util.Objects;

/**
 * The three parts of one message in one language, as they were read from the resource.
 *
 * <p>Still unrendered: the placeholders are in place. docs/12 §12.4 keeps templates out of the code,
 * so nothing in Java ever holds a sentence a person will read.
 *
 * @param language the language this text is written in, as a BCP 47 tag
 */
public record NotificationTemplate(String language, String subject, String text, String html) {

    public NotificationTemplate {
        Objects.requireNonNull(language, "language");
        Objects.requireNonNull(subject, "subject");
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(html, "html");
    }
}
