package com.fitness.notification.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.notification.internal.domain.Notification;
import com.fitness.notification.internal.domain.NotificationType;
import com.fitness.notification.internal.template.RenderedMessage;
import com.fitness.notification.internal.template.TemplateCatalog;
import com.fitness.notification.internal.template.TemplateRenderer;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** Rendering against the real templates, which is the only way to know they say anything. */
class NotificationRendererTest {

    private static final Instant NOW = Instant.parse("2026-08-20T09:00:00Z");
    private static final UUID USER = UUID.randomUUID();

    private final NotificationRenderer renderer = new NotificationRenderer(
            new TemplateCatalog(), new TemplateRenderer(), JsonMapper.builder().build());

    private final Recipient recipient = new Recipient(USER, "ada@example.test", "Ада", "ru");

    @Test
    void aNotificationRendersInTheLanguageItWasStoredWith() {
        RenderedMessage message = renderer.render(
                notification(NotificationType.PASSWORD_RESET, "ru",
                        "{\"email\":\"ada@example.test\",\"link\":\"https://f.example/reset?token=t\"}"),
                recipient);

        assertThat(message.subject()).isEqualTo("Сброс пароля");
        assertThat(message.text()).contains("https://f.example/reset?token=t");
        assertThat(message.html()).contains("<a href=\"https://f.example/reset?token=t\">");
    }

    /** docs/52 §8: the recipient's own name is refreshed rather than replayed from the payload. */
    @Test
    void theGreetingUsesTheNameAsItIsNow() {
        RenderedMessage message = renderer.render(
                notification(NotificationType.PASSWORD_RESET, "ru",
                        "{\"recipientName\":\"Old name\",\"email\":\"a@b.test\",\"link\":\"x\"}"),
                recipient);

        assertThat(message.text()).contains("Ада").doesNotContain("Old name");
    }

    /** docs/12 §12.2: several accumulated events become one email. */
    @Test
    @DisplayName("A digest holds every message it covers, under one subject")
    void aDigestWrapsTheIndividualMessages() {
        RenderedMessage digest = renderer.renderDigest(
                List.of(
                        notification(NotificationType.PLAN_ASSIGNED, "en",
                                "{\"planName\":\"Push/Pull\",\"otherPartyName\":\"Bob\"}"),
                        notification(NotificationType.VIDEO_EXPIRING, "en",
                                "{\"expiresOn\":\"2026-09-01\"}")),
                recipient);

        assertThat(digest.subject()).isEqualTo("Your updates");
        assertThat(digest.text()).contains("Push/Pull").contains("2026-09-01");
        assertThat(digest.html()).contains("Push/Pull").contains("2026-09-01").contains("<hr>");
    }

    /**
     * The parts were escaped when they were rendered, and the wrapper interpolates them raw. This
     * is the test that the first half of that sentence is true.
     */
    @Test
    void markupInAValueIsStillEscapedInsideADigest() {
        RenderedMessage digest = renderer.renderDigest(
                List.of(notification(NotificationType.PLAN_ASSIGNED, "en",
                        "{\"planName\":\"<script>x</script>\",\"otherPartyName\":\"Bob\"}")),
                recipient);

        assertThat(digest.html()).contains("&lt;script&gt;").doesNotContain("<script>");
    }

    private static Notification notification(NotificationType type, String language, String payload) {
        return new Notification(
                UUID.randomUUID(), USER, type, payload, type + ":" + UUID.randomUUID(), language, NOW);
    }
}
