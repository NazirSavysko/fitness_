package com.fitness.configuration.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The numbers of docs/12 §12.2 and §12.5, and the two paths the links in emails point at.
 *
 * <p>Typed configuration rather than constants because docs/28 §28.1 wants a deployment to be a
 * filled-in {@code .env}, and because a rate limit that can only be changed by a rebuild is a rate
 * limit nobody will change when the mail provider complains.
 *
 * @param hourlyEmailLimit  docs/12 §12.5: emails to one person per hour
 * @param digestInterval    docs/12 §12.2: at most one summary in this long
 * @param queueBatchSize    how many deliveries one sweep of the queue picks up
 * @param verifyEmailPath   where the verification link lands, appended to {@code APP_PUBLIC_URL}
 * @param passwordResetPath where the reset link lands, appended to {@code APP_PUBLIC_URL}
 */
@ConfigurationProperties("app.notification")
public record NotificationProperties(
        @DefaultValue("20") int hourlyEmailLimit,
        @DefaultValue("24h") Duration digestInterval,
        @DefaultValue("100") int queueBatchSize,
        @DefaultValue("/verify-email") String verifyEmailPath,
        @DefaultValue("/reset-password") String passwordResetPath
) {

    public NotificationProperties {
        if (hourlyEmailLimit < 1) {
            throw new IllegalArgumentException(
                    "NOTIFICATION_HOURLY_EMAIL_LIMIT must be at least 1, but was " + hourlyEmailLimit
                            + ". See .env.example.");
        }
        if (digestInterval.isNegative() || digestInterval.isZero() || digestInterval.toDays() > 7) {
            throw new IllegalArgumentException(
                    "NOTIFICATION_DIGEST_INTERVAL must be positive and at most seven days, but was "
                            + digestInterval + ". See .env.example.");
        }
        if (queueBatchSize < 1 || queueBatchSize > 1000) {
            throw new IllegalArgumentException(
                    "NOTIFICATION_QUEUE_BATCH_SIZE must be between 1 and 1000, but was "
                            + queueBatchSize + ". See .env.example.");
        }
        requirePath(verifyEmailPath, "NOTIFICATION_VERIFY_EMAIL_PATH");
        requirePath(passwordResetPath, "NOTIFICATION_PASSWORD_RESET_PATH");
    }

    private static void requirePath(String value, String variable) {
        if (!value.startsWith("/")) {
            throw new IllegalArgumentException(
                    variable + " must start with '/', but was '" + value + "'. See .env.example.");
        }
    }
}
