package com.fitness.notification.internal.template;

/**
 * A template resource is missing, malformed, or interpolates something its type never supplies.
 *
 * <p>Thrown while the catalogue is being built, which happens at startup. A broken template that
 * only shows itself when somebody registers is a broken template discovered by a user.
 */
public class TemplateFormatException extends RuntimeException {

    public TemplateFormatException(String message) {
        super(message);
    }
}
