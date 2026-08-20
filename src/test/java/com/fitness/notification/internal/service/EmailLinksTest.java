package com.fitness.notification.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.configuration.properties.ApplicationUrlProperties;
import com.fitness.configuration.properties.NotificationProperties;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * docs/52 §7: links are built from {@code APP_PUBLIC_URL} and never from a request header.
 *
 * <p>There is no test here that forges a {@code Host} header, because there is nothing to forge it
 * at: this class takes no request and the module has no access to one. That is the point — the
 * property is structural rather than checked at runtime.
 */
class EmailLinksTest {

    private final NotificationProperties properties = new NotificationProperties(
            20, Duration.ofHours(24), 100, "/verify-email", "/reset-password");

    @Test
    void theVerificationLinkIsBuiltFromTheConfiguredAddress() {
        assertThat(links("https://fitness.example.com").verifyEmail("abc123"))
                .isEqualTo("https://fitness.example.com/verify-email?token=abc123");
    }

    @Test
    void theResetLinkIsBuiltFromTheConfiguredAddress() {
        assertThat(links("https://fitness.example.com").resetPassword("abc123"))
                .isEqualTo("https://fitness.example.com/reset-password?token=abc123");
    }

    @Test
    @DisplayName("A trailing slash in the configured address does not produce a double slash")
    void theBaseAddressIsNormalised() {
        assertThat(links("https://fitness.example.com/").verifyEmail("t"))
                .isEqualTo("https://fitness.example.com/verify-email?token=t");
    }

    /** A token is opaque bytes; anything in it that would break a URL is encoded. */
    @Test
    void theTokenIsUrlEncoded() {
        assertThat(links("https://fitness.example.com").verifyEmail("a b&c=d"))
                .isEqualTo("https://fitness.example.com/verify-email?token=a+b%26c%3Dd");
    }

    private EmailLinks links(String publicUrl) {
        return new EmailLinks(
                new ApplicationUrlProperties(publicUrl, "https://app.example.com"), properties);
    }
}
