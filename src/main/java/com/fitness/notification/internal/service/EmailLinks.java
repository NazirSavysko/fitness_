package com.fitness.notification.internal.service;

import com.fitness.configuration.properties.ApplicationUrlProperties;
import com.fitness.configuration.properties.NotificationProperties;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The links that go into emails, built from configuration and from nothing else.
 *
 * <p>docs/52 §7: never from a request header. A {@code Host} header is supplied by whoever is
 * making the request, so a link built from it points wherever the attacker said — and a
 * password-reset link that points at somebody else's server is that person's password. The value
 * comes from {@code APP_PUBLIC_URL}, which {@code ApplicationUrlProperties} refuses to start
 * without.
 */
@Component
@RequiredArgsConstructor
public class EmailLinks {

    private final ApplicationUrlProperties urls;
    private final NotificationProperties properties;

    public String verifyEmail(String token) {
        return withToken(properties.verifyEmailPath(), token);
    }

    public String resetPassword(String token) {
        return withToken(properties.passwordResetPath(), token);
    }

    private String withToken(String path, String token) {
        String base = urls.publicUrl().endsWith("/")
                ? urls.publicUrl().substring(0, urls.publicUrl().length() - 1)
                : urls.publicUrl();
        return base + path + "?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
    }
}
