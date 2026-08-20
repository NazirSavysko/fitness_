package com.fitness.notification.internal.template;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TemplateRendererTest {

    private final TemplateRenderer renderer = new TemplateRenderer();

    /**
     * docs/52 §8: sanitise everything interpolated. A person can put anything in their name, and it
     * ends up in an email somebody else reads.
     */
    @Test
    @DisplayName("Markup in a value is escaped in the HTML body")
    void interpolatedValuesAreEscapedInHtml() {
        NotificationTemplate template = new NotificationTemplate(
                "en", "Hello {{name}}", "Hello {{name}}", "<p>Hello {{name}}</p>");

        RenderedMessage rendered = renderer.render(
                template, Map.of("name", "<script>steal()</script>"));

        assertThat(rendered.html()).contains("&lt;script&gt;").doesNotContain("<script>");
        assertThat(rendered.text()).contains("<script>steal()</script>");
    }

    /** A carriage return in a subject line is header injection, not a formatting choice. */
    @Test
    void theSubjectIsForcedOntoOneLine() {
        NotificationTemplate template = new NotificationTemplate(
                "en", "New message from {{name}}", "body", "<p>body</p>");

        RenderedMessage rendered = renderer.render(
                template, Map.of("name", "Bob\nBcc: victim@example.test"));

        assertThat(rendered.subject()).doesNotContain("\n").doesNotContain("\r");
    }

    /** Only the digest wrapper uses it, and only for parts this class has already escaped. */
    @Test
    void tripleBracesInterpolateWithoutEscaping() {
        NotificationTemplate template = new NotificationTemplate("en", "s", "t", "{{{items}}}");

        assertThat(renderer.render(template, Map.of("items", "<p>one</p>")).html())
                .isEqualTo("<p>one</p>");
    }

    @Test
    void aMissingValueLeavesNothingBehindRatherThanAPlaceholder() {
        NotificationTemplate template = new NotificationTemplate("en", "s", "Hi {{name}}", "<p>x</p>");

        assertThat(renderer.render(template, Map.of()).text()).isEqualTo("Hi ");
    }

    @Test
    void placeholdersAreFoundInBothBraceForms() {
        assertThat(TemplateRenderer.placeholdersIn("{{a}} and {{{b}}}")).containsExactly("a", "b");
    }
}
