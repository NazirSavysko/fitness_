package com.fitness.exercise.internal.video;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

@Component
public final class YouTubeUrlParser implements VideoUrlParser {

    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9_-]{6,64}");

    @Override
    public boolean supports(URI uri) {
        return VideoUriSupport.isSafeHttpUri(uri, "youtube.com", "www.youtube.com", "youtu.be");
    }

    @Override
    public VideoReference parse(URI uri) {
        if (!supports(uri)) {
            throw new IllegalArgumentException("URL is not an allowed YouTube URL");
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        String key = host.equals("youtu.be") ? shortLinkKey(uri) : youtubeKey(uri);
        return new VideoReference(VideoProvider.YOUTUBE, key, VideoUriSupport.startOffset(uri));
    }

    private static String shortLinkKey(URI uri) {
        String path = normalizedPath(uri);
        if (path.indexOf('/', 1) >= 0) {
            throw new IllegalArgumentException("YouTube short URL path is invalid");
        }
        return VideoUriSupport.requireKey(path.length() <= 1 ? null : path.substring(1), KEY);
    }

    private static String youtubeKey(URI uri) {
        String path = normalizedPath(uri);
        if (path.equals("/watch")) {
            return VideoUriSupport.requireKey(VideoUriSupport.query(uri).get("v"), KEY);
        }
        if (path.startsWith("/embed/") && path.indexOf('/', "/embed/".length()) < 0) {
            return VideoUriSupport.requireKey(path.substring("/embed/".length()), KEY);
        }
        throw new IllegalArgumentException("Unsupported YouTube URL shape");
    }

    private static String normalizedPath(URI uri) {
        @Nullable String path = uri.getPath();
        if (path == null || path.isBlank()) {
            return "/";
        }
        return path.length() > 1 && path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
    }
}
