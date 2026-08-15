package com.fitness.exercise.internal.seed;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;
import java.util.regex.Pattern;
import org.springframework.core.io.ResourceLoader;

final class SeedMapping {

    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^a-z0-9]+");

    private final Properties values;

    private SeedMapping(Properties values) {
        this.values = values;
    }

    static SeedMapping load(ResourceLoader resources, String location) {
        Properties values = new Properties();
        try (InputStream input = resources.getResource(location).getInputStream()) {
            values.load(input);
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read exercise seed mapping resource " + location, exception);
        }
        return new SeedMapping(values);
    }

    Optional<String> find(String namespace, String sourceValue) {
        return Optional.ofNullable(values.getProperty(namespace + "." + slug(sourceValue)))
                .map(String::trim)
                .filter(value -> !value.isEmpty());
    }

    static String slug(String value) {
        String normalized = NON_ALPHANUMERIC.matcher(value.trim().toLowerCase(Locale.ROOT))
                .replaceAll("-");
        return normalized.replaceAll("^-|-$", "");
    }
}
