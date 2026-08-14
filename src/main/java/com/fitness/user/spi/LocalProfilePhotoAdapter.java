package com.fitness.user.spi;

import java.util.Objects;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Temporary adapter until the media module supplies ownership and upload-state validation. */
@Component
@Profile({"local", "test"})
final class LocalProfilePhotoAdapter implements ProfilePhotoPort {

    @Override
    public void requireUsableProfilePhoto(UUID ownerUserId, UUID mediaId) {
        Objects.requireNonNull(ownerUserId, "ownerUserId");
        Objects.requireNonNull(mediaId, "mediaId");
    }
}
