package com.fitness.user.spi;

import java.util.UUID;

/**
 * Consumer-owned port implemented by the future media module. An implementation must reject a
 * media id unless it is an uploaded profile photo owned by the supplied user.
 */
public interface ProfilePhotoPort {

    void requireUsableProfilePhoto(UUID ownerUserId, UUID mediaId);
}
