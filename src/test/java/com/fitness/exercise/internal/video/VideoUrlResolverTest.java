package com.fitness.exercise.internal.video;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class VideoUrlResolverTest {

    private VideoUrlResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new VideoUrlResolver(List.of(new YouTubeUrlParser(), new VimeoUrlParser()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("validUrls")
    void parsesSupportedShapes(String url, VideoProvider provider, String key, Integer startSeconds) {
        assertThat(resolver.resolve(url))
                .isEqualTo(new VideoReference(provider, key, startSeconds));
    }

    @ParameterizedTest(name = "rejects {0}")
    @MethodSource("invalidUrls")
    void rejectsMalformedAndNonWhitelistedUrls(String url) {
        assertThatIllegalArgumentException().isThrownBy(() -> resolver.resolve(url));
    }

    @Test
    void explicitRequestOffsetOverridesTheOffsetEmbeddedInTheUrl() {
        VideoReference parsed = resolver.resolve("https://youtu.be/ABCdef12345?t=30");

        assertThat(parsed.withStartSeconds(75))
                .isEqualTo(new VideoReference(VideoProvider.YOUTUBE, "ABCdef12345", 75));
        assertThat(parsed.withStartSeconds(null)).isSameAs(parsed);
    }

    private static Stream<Arguments> validUrls() {
        return Stream.of(
                Arguments.of(
                        "https://www.youtube.com/watch?v=ABCdef12345",
                        VideoProvider.YOUTUBE, "ABCdef12345", null),
                Arguments.of(
                        "https://youtube.com/watch?v=ABCdef12345&t=1m30s",
                        VideoProvider.YOUTUBE, "ABCdef12345", 90),
                Arguments.of(
                        "https://youtu.be/ABCdef12345?start=42",
                        VideoProvider.YOUTUBE, "ABCdef12345", 42),
                Arguments.of(
                        "https://www.youtube.com/embed/ABCdef12345#t=1h2m3s",
                        VideoProvider.YOUTUBE, "ABCdef12345", 3723),
                Arguments.of(
                        "http://youtu.be/ABCdef12345#90s",
                        VideoProvider.YOUTUBE, "ABCdef12345", 90),
                Arguments.of(
                        "https://vimeo.com/123456789",
                        VideoProvider.VIMEO, "123456789", null),
                Arguments.of(
                        "https://www.vimeo.com/123456789?t=75s",
                        VideoProvider.VIMEO, "123456789", 75),
                Arguments.of(
                        "https://player.vimeo.com/video/123456789#t=2m5s",
                        VideoProvider.VIMEO, "123456789", 125)
        );
    }

    private static Stream<Arguments> invalidUrls() {
        return Stream.of(
                Arguments.of("not a URL"),
                Arguments.of("https://example.com/watch?v=ABCdef12345"),
                Arguments.of("https://youtube.com.evil.example/watch?v=ABCdef12345"),
                Arguments.of("https://evil.example/?next=https://youtube.com/watch?v=ABCdef12345"),
                Arguments.of("https://youtube.com@evil.example/watch?v=ABCdef12345"),
                Arguments.of("https://www.youtube.com:8443/watch?v=ABCdef12345"),
                Arguments.of("ftp://www.youtube.com/watch?v=ABCdef12345"),
                Arguments.of("https://www.youtube-nocookie.com/embed/ABCdef12345"),
                Arguments.of("https://www.youtube.com/watch"),
                Arguments.of("https://www.youtube.com/shorts/ABCdef12345"),
                Arguments.of("https://youtu.be/x"),
                Arguments.of("https://youtu.be/ABCdef12345?t=-1"),
                Arguments.of("https://vimeo.com/not-a-number"),
                Arguments.of("https://player.vimeo.com/123456789"),
                Arguments.of(" https://vimeo.com/123456789")
        );
    }
}
