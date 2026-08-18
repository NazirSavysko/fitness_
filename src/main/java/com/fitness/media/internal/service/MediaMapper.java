package com.fitness.media.internal.service;

import com.fitness.media.api.MediaFileSummary;
import com.fitness.media.internal.domain.MediaFile;

/** Manual mapping to the read model. No entity and no storage key leaves this class. */
final class MediaMapper {

    private MediaMapper() {
    }

    static MediaFileSummary toSummary(MediaFile file) {
        return new MediaFileSummary(
                file.getId(),
                file.getOwnerUserId(),
                file.getPurpose(),
                file.getStatus(),
                file.getContentType(),
                file.getSizeBytes(),
                file.getDurationSec(),
                file.getUploadedAt(),
                file.getExpiresAt(),
                file.getDeletedAt());
    }
}
