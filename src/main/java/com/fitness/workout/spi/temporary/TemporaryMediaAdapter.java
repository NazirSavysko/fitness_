package com.fitness.workout.spi.temporary;

import com.fitness.workout.spi.MediaPort;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Until {@code media} exists there is nowhere to put a file, so no upload link can be issued.
 *
 * <p>In practice this is unreachable: the video path asks {@code coaching} first, and the stand-in
 * there refuses every request already. It exists so the wiring is complete and so the real adapter
 * has an obvious place to replace.
 */
@Component
@TemporaryPortImplementation(replacedBy = "media")
public class TemporaryMediaAdapter implements MediaPort {

    @Override
    public Optional<MediaUploadTicket> requestVideoUpload(UUID ownerUserId, VideoUploadRequest request) {
        return Optional.empty();
    }

    @Override
    public boolean markUploaded(UUID mediaFileId, UUID ownerUserId) {
        return false;
    }

    @Override
    public void delete(UUID mediaFileId, UUID ownerUserId) {
        // No file was ever stored, so there is nothing to remove.
    }
}
