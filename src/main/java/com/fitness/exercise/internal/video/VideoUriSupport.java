package com.fitness.exercise.internal.video;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

final class VideoUriSupport {

    private static final Pattern OFFSET = Pattern.compile(
            "(?i)^(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)(?:s)?)?$"
    );

    private VideoUriSupport() {
    }

    static boolean isSafeHttpUri(URI uri, String... allowedHosts) {
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || host == null || uri.getUserInfo() != null || uri.getPort() != -1
                || !(scheme.equalsIgnoreCase("https") || scheme.equalsIgnoreCase("http"))) {
            return false;
        }
        String normalizedHost = host.toLowerCase(Locale.ROOT);
        for (String allowedHost : allowedHosts) {
            if (normalizedHost.equals(allowedHost)) {
                return true;
            }
        }
        return false;
    }

    static Map<String, String> query(URI uri) {
        return parameters(uri.getRawQuery());
    }

    static Map<String, String> fragment(URI uri) {
        return parameters(uri.getRawFragment());
    }

    private static Map<String, String> parameters(@Nullable String encoded) {
        if (encoded == null || encoded.isBlank()) {
            return Map.of();
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (String pair : encoded.split("&")) {
            int separator = pair.indexOf('=');
            String name = decode(separator < 0 ? pair : pair.substring(0, separator));
            String value = decode(separator < 0 ? "" : pair.substring(separator + 1));
            result.putIfAbsent(name, value);
        }
        return Map.copyOf(result);
    }

    private static String decode(String value) {
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Video URL contains invalid percent encoding", exception);
        }
    }

    static @Nullable Integer startOffset(URI uri) {
        Map<String, String> query = query(uri);
        String value = query.get("start");
        if (value == null) {
            value = query.get("t");
        }
        if (value == null) {
            Map<String, String> fragment = fragment(uri);
            value = fragment.get("t");
            if (value == null && uri.getRawFragment() != null && !uri.getRawFragment().contains("=")) {
                value = decode(uri.getRawFragment());
            }
        }
        return value == null || value.isBlank() ? null : parseOffset(value);
    }

    static int parseOffset(String rawOffset) {
        String value = rawOffset.strip();
        Matcher matcher = OFFSET.matcher(value);
        if (!matcher.matches() || matcher.group(1) == null
                && matcher.group(2) == null && matcher.group(3) == null) {
            throw new IllegalArgumentException("Video start offset has an invalid format");
        }
        try {
            int hours = number(matcher.group(1));
            int minutes = number(matcher.group(2));
            int seconds = number(matcher.group(3));
            return Math.addExact(
                    Math.addExact(Math.multiplyExact(hours, 3600), Math.multiplyExact(minutes, 60)),
                    seconds
            );
        } catch (NumberFormatException | ArithmeticException exception) {
            throw new IllegalArgumentException("Video start offset is too large", exception);
        }
    }

    private static int number(@Nullable String value) {
        return value == null ? 0 : Integer.parseInt(value);
    }

    static String requireKey(@Nullable String key, Pattern pattern) {
        if (key == null || !pattern.matcher(key).matches()) {
            throw new IllegalArgumentException("Video URL does not contain a valid video key");
        }
        return key;
    }
}
