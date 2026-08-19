package com.fitness.chat.internal.domain;

/** The bounds of docs/10 §10.4 that the aggregate itself enforces, whatever the transport allowed. */
public final class ChatLimits {

    public static final int MAX_BODY_LENGTH = 4000;
    public static final int MAX_COMMENT_LENGTH = 2000;
    public static final int MAX_ATTACHMENTS = 5;
    public static final int MAX_PAGE_SIZE = 50;

    private ChatLimits() {
    }

    static String requiredBody(String body, int maximum) {
        String trimmed = body.strip();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("A message needs something in it");
        }
        if (trimmed.length() > maximum) {
            throw new IllegalArgumentException("A message may be at most " + maximum + " characters");
        }
        return trimmed;
    }
}
