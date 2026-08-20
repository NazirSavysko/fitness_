package com.fitness.notification.internal.service;

import com.fitness.notification.internal.domain.Notification;
import com.fitness.notification.internal.domain.NotificationPayload;
import com.fitness.notification.internal.template.NotificationTemplate;
import com.fitness.notification.internal.template.RenderedMessage;
import com.fitness.notification.internal.template.TemplateCatalog;
import com.fitness.notification.internal.template.TemplateRenderer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Turns stored notifications into the message that will actually be sent.
 *
 * <p>Also the place a digest is assembled (docs/12 §12.2): several notifications become one email by
 * rendering each of them and dropping the results into a wrapper. Each part was escaped when it was
 * rendered, which is why the wrapper is allowed to interpolate them raw and why nothing else is.
 */
@Component
@RequiredArgsConstructor
public class NotificationRenderer {

    private static final TypeReference<Map<String, String>> PAYLOAD = new TypeReference<>() { };
    private static final String TEXT_SEPARATOR = "\n\n----------\n\n";

    private final TemplateCatalog catalog;
    private final TemplateRenderer renderer;
    private final ObjectMapper json;

    public RenderedMessage render(Notification notification, Recipient recipient) {
        NotificationTemplate template = catalog.find(notification.type(), notification.language());
        return renderer.render(template, valuesOf(notification, recipient));
    }

    /**
     * One email covering several notifications.
     *
     * <p>The language is taken from the first of them, which is the recipient's language at the
     * moment the oldest of these events happened. They will all be the same unless somebody changed
     * languages mid-window, and picking any one of them is better than sending two emails.
     */
    public RenderedMessage renderDigest(List<Notification> notifications, Recipient recipient) {
        List<String> texts = new ArrayList<>();
        List<String> htmls = new ArrayList<>();
        for (Notification notification : notifications) {
            RenderedMessage part = render(notification, recipient);
            texts.add(part.subject() + "\n\n" + part.text());
            htmls.add("<h3>" + TemplateRenderer.escapeHtml(part.subject()) + "</h3>\n" + part.html());
        }
        Map<String, String> values = new HashMap<>();
        values.put(NotificationPayload.RECIPIENT_NAME, recipient.displayName());
        values.put(NotificationPayload.APP_URL, appUrlOf(notifications));
        values.put("items", String.join(TEXT_SEPARATOR, texts));

        NotificationTemplate wrapper = catalog.digest(notifications.getFirst().language());
        RenderedMessage asText = renderer.render(wrapper, values);
        values.put("items", String.join("\n<hr>\n", htmls));
        RenderedMessage asHtml = renderer.render(wrapper, values);
        return new RenderedMessage(asText.subject(), asText.text(), asHtml.html());
    }

    private Map<String, String> valuesOf(Notification notification, Recipient recipient) {
        Map<String, String> values = new HashMap<>(deserialize(notification.payload()));
        // The name is refreshed rather than replayed: somebody who changed their name last week
        // should not be greeted by the old one in an email queued yesterday.
        values.put(NotificationPayload.RECIPIENT_NAME, recipient.displayName());
        return values;
    }

    private String appUrlOf(List<Notification> notifications) {
        return deserialize(notifications.getFirst().payload())
                .getOrDefault(NotificationPayload.APP_URL, "");
    }

    private Map<String, String> deserialize(String payload) {
        return json.readValue(payload, PAYLOAD);
    }
}
