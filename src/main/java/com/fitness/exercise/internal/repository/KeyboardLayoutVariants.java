package com.fitness.exercise.internal.repository;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

final class KeyboardLayoutVariants {

    private static final String ENGLISH = "qwertyuiop[]asdfghjkl;'zxcvbnm,.";
    private static final String RUSSIAN = "йцукенгшщзхъфывапролджэячсмитьбю";
    private static final String UKRAINIAN = "йцукенгшщзхїфівапролджєячсмитьбю";

    private KeyboardLayoutVariants() {
    }

    static Set<String> of(String rawQuery) {
        String query = rawQuery.strip().toLowerCase(Locale.ROOT);
        LinkedHashSet<String> variants = new LinkedHashSet<>();
        variants.add(query);
        variants.add(translate(query, ENGLISH, RUSSIAN));
        variants.add(translate(query, RUSSIAN, ENGLISH));
        variants.add(translate(query, ENGLISH, UKRAINIAN));
        variants.add(translate(query, UKRAINIAN, ENGLISH));
        variants.remove("");
        return Set.copyOf(variants);
    }

    private static String translate(String input, String source, String target) {
        StringBuilder translated = new StringBuilder(input.length());
        for (int index = 0; index < input.length(); index++) {
            char current = input.charAt(index);
            int mapped = source.indexOf(current);
            translated.append(mapped < 0 ? current : target.charAt(mapped));
        }
        return translated.toString();
    }
}
