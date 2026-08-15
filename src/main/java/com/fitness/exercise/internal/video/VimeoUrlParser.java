package com.fitness.exercise.internal.video;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public final class VimeoUrlParser implements VideoUrlParser {

    private static final Pattern KEY = Pattern.compile("[0-9]{1,20}");

    @Override
    public boolean supports(URI uri) {
        return VideoUriSupport.isSafeHttpUri(
                uri,
                "vimeo.com",
                "www.vimeo.com",
                "player.vimeo.com"
        );
    }

    @Override
    public VideoReference parse(URI uri) {
        if (!supports(uri)) {
            throw new IllegalArgumentException("URL is not an allowed Vimeo URL");
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        String path = normalizedPath(uri);
        String prefix = host.equals("player.vimeo.com") ? "/video/" : "/";
        if (!path.startsWith(prefix) || path.indexOf('/', prefix.length()) >= 0) {
            throw new IllegalArgumentException("Unsupported Vimeo URL shape");
        }
        String key = VideoUriSupport.requireKey(path.substring(prefix.length()), KEY);
        return new VideoReference(VideoProvider.VIMEO, key, VideoUriSupport.startOffset(uri));
    }

    private static String normalizedPath(URI uri) {
        String path = uri.getPath();
        if (path == null || path.isBlank()) {
            return "/";
        }
        return path.length() > 1 && path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
    }
}
