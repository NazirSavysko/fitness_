package com.fitness.media.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * docs/11 §11.4 and §13 of the brief: there is no permanent URL, anywhere.
 *
 * <p>This is a rule about the shape of the API rather than about the behaviour of a method, and it is
 * the kind that erodes quietly. Somebody will eventually want a URL they can put in an {@code <img>}
 * tag and cache, and nothing about adding one reads as removing a safety property — until a leaked
 * link is a leaked video for as long as the object exists.
 *
 * <p>So the absence is asserted: every type that carries a URL out of this module carries the moment
 * it dies alongside it, and no facade method hands back a naked string.
 */
class NoPermanentLinkTest {

    @Test
    void everyRecordThatCarriesAUrlAlsoCarriesItsExpiry() {
        List<String> offenders = new ArrayList<>();
        for (Class<?> type : apiRecords()) {
            boolean carriesUrl = Arrays.stream(type.getRecordComponents())
                    .anyMatch(component -> nameSuggestsUrl(component.getName()));
            boolean carriesExpiry = Arrays.stream(type.getRecordComponents())
                    .anyMatch(component -> component.getName().toLowerCase(Locale.ROOT)
                            .contains("expires"));
            if (carriesUrl && !carriesExpiry) {
                offenders.add(type.getSimpleName());
            }
        }

        assertThat(offenders)
                .as("a link leaving this module without an expiry is a permanent link")
                .isEmpty();
    }

    /**
     * A method returning {@code String} is how a permanent link would arrive: the type says nothing,
     * so nothing stops it being stored. Links leave as {@link MediaViewLink} or not at all.
     */
    @Test
    void noFacadeMethodReturnsABareString() {
        List<String> offenders = Arrays.stream(MediaFacade.class.getDeclaredMethods())
                .filter(method -> method.getReturnType() == String.class)
                .map(Method::getName)
                .toList();

        assertThat(offenders).isEmpty();
    }

    /** The scan has to be looking at something, or it passes by finding nothing. */
    @Test
    void theScanFindsTheTypesItIsSupposedToBeWatching()  {
        assertThat(apiRecords())
                .extracting(Class::getSimpleName)
                .contains("MediaViewLink", "MediaUploadTicket");

        assertThat(Arrays.stream(MediaViewLink.class.getRecordComponents())
                        .map(RecordComponent::getName))
                .containsExactly("url", "expiresAt");
    }

    private static List<Class<?>> apiRecords() {
        return List.of(
                MediaViewLink.class,
                MediaUploadTicket.class,
                MediaUploadRequest.class,
                MediaFileSummary.class);
    }

    private static boolean nameSuggestsUrl(String componentName) {
        String lowered = componentName.toLowerCase(Locale.ROOT);
        return lowered.contains("url") || lowered.contains("link") || lowered.contains("href");
    }
}
