package com.fitness.exercise.internal.video;

import java.net.URI;

public sealed interface VideoUrlParser permits YouTubeUrlParser, VimeoUrlParser {

    boolean supports(URI uri);

    VideoReference parse(URI uri);
}
