package com.fitness.exercise.internal.video;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public final class VideoUrlResolver {

    private final List<VideoUrlParser> parsers;

    public VideoReference resolve(String rawUrl) {
        Objects.requireNonNull(rawUrl, "rawUrl");
        if (rawUrl.isBlank() || !rawUrl.equals(rawUrl.strip()) || rawUrl.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("Video URL is blank or contains whitespace");
        }
        try {
            return resolve(new URI(rawUrl));
        } catch (URISyntaxException exception) {
            throw new IllegalArgumentException("Video URL is malformed", exception);
        }
    }

    public VideoReference resolve(URI uri) {
        Objects.requireNonNull(uri, "uri");
        return parsers.stream()
                .filter(parser -> parser.supports(uri))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Video URL host is not allowed"))
                .parse(uri);
    }
}
