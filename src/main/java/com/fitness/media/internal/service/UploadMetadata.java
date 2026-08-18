package com.fitness.media.internal.service;

import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The user metadata carried on a stored object, and the mechanism behind "do not trust the client".
 *
 * <p>docs/11 §11.3 wants a video's duration verified after upload rather than taken on the client's
 * word. An S3 {@code HEAD} does not report how long a video is — storage knows the byte count and the
 * content type and nothing about containers. Reading the real length means parsing the file's own
 * header, which would mean pulling bytes through this application, and docs/11 §11.4 exists to stop
 * exactly that.
 *
 * <p>What is done instead: the declared duration is written into the object's user metadata and
 * <strong>signed into the upload link</strong>. The client cannot alter it without invalidating the
 * signature, so the value read back at confirmation is provably the one that was validated against
 * the limit when permission was granted — not something substituted afterwards. A video that arrives
 * without it is refused rather than accepted with an unknown length.
 *
 * <p>This pins the value; it does not measure the file. A client that lies at both ends — declaring
 * sixty seconds and uploading ten minutes of video under sixty seconds' worth of bytes — is not
 * caught by this, and the size limit is what bounds the damage. Measuring properly needs a bounded
 * ranged read of the container header, which is a deliberate next step and not this one.
 */
final class UploadMetadata {

    /** Lower case because storage normalises metadata keys, and the read side has to match. */
    static final String DURATION_SECONDS = "duration-sec";

    private UploadMetadata() {
    }

    static Map<String, String> forDuration(@Nullable Integer durationSec) {
        return durationSec == null
                ? Map.of()
                : Map.of(DURATION_SECONDS, Integer.toString(durationSec));
    }

    /** Empty when the object carries no duration, or one that is not a number we would have written. */
    static Optional<Integer> durationOf(Map<String, String> metadata) {
        String declared = metadata.get(DURATION_SECONDS);
        if (declared == null) {
            return Optional.empty();
        }
        try {
            int seconds = Integer.parseInt(declared.strip());
            return seconds > 0 ? Optional.of(seconds) : Optional.empty();
        } catch (NumberFormatException notANumber) {
            return Optional.empty();
        }
    }
}
