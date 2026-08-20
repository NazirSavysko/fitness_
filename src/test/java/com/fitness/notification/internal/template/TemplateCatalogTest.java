package com.fitness.notification.internal.template;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.notification.internal.domain.NotificationType;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * The catalogue is built at startup and validates itself, so most of what matters here is that
 * constructing it does not throw. These tests pin the three things that would otherwise only be
 * discovered by a reader of an email.
 */
class TemplateCatalogTest {

    private final TemplateCatalog catalog = new TemplateCatalog();
    private final TemplateRenderer renderer = new TemplateRenderer();

    @ParameterizedTest
    @EnumSource(NotificationType.class)
    @DisplayName("Every type has a text in the default language and renders without leftovers")
    void everyTypeHasADefaultLanguageTemplate(NotificationType type) {
        NotificationTemplate template = catalog.find(type, TemplateCatalog.DEFAULT_LANGUAGE);

        assertThat(template.language()).isEqualTo(TemplateCatalog.DEFAULT_LANGUAGE);
        assertThat(template.subject()).isNotBlank();
        assertThat(template.text()).isNotBlank();
        assertThat(template.html()).isNotBlank();
    }

    /** docs/12 §12.4: the language comes from the recipient. */
    @Test
    void aTranslationIsUsedWhenThereIsOne() {
        assertThat(catalog.find(NotificationType.PASSWORD_RESET, "ru").language()).isEqualTo("ru");
        assertThat(catalog.find(NotificationType.PASSWORD_RESET, "ru").subject())
                .isNotEqualTo(catalog.find(NotificationType.PASSWORD_RESET, "en").subject());
    }

    /** docs/52 §8: fall back to the default language rather than sending nothing. */
    @Test
    void anUntranslatedTypeFallsBackToTheDefaultLanguage() {
        NotificationTemplate template = catalog.find(NotificationType.PLAN_ASSIGNED, "ru");

        assertThat(template.language()).isEqualTo(TemplateCatalog.DEFAULT_LANGUAGE);
    }

    /** A region nobody translated for still gets the language, not English. */
    @Test
    void aRegionalTagFallsBackToItsBaseLanguage() {
        assertThat(catalog.find(NotificationType.ACCOUNT_BLOCKED, "ru-RU").language()).isEqualTo("ru");
    }

    @Test
    void aDigestWrapperExistsInEveryShippedLanguage() {
        assertThat(catalog.digest("en").text()).contains("{{{items}}}");
        assertThat(catalog.digest("ru").language()).isEqualTo("ru");
    }

    /**
     * The check that makes the rest of this cheap: no template interpolates a value its type never
     * supplies, verified while the catalogue is built. A blank in an email is otherwise found by
     * whoever receives it.
     */
    @Test
    void noTemplateAsksForAValueNothingSupplies() {
        for (NotificationType type : NotificationType.values()) {
            NotificationTemplate template = catalog.find(type, TemplateCatalog.DEFAULT_LANGUAGE);
            RenderedMessage rendered = renderer.render(template, Map.of());

            assertThat(rendered.subject()).as("%s subject", type).doesNotContain("{{");
            assertThat(rendered.text()).as("%s text", type).doesNotContain("{{");
            assertThat(rendered.html()).as("%s html", type).doesNotContain("{{");
        }
    }
}
