package com.fitness.workout.internal.service;

import com.fitness.auth.api.CurrentUser;
import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ConflictException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.workout.internal.domain.WorkoutLimits;
import com.fitness.workout.internal.domain.WorkoutSession;
import com.fitness.workout.internal.domain.WorkoutSet;
import com.fitness.workout.internal.domain.WorkoutVideo;
import com.fitness.workout.internal.repository.WorkoutStore;
import com.fitness.workout.spi.MediaPort;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * docs/11 §11.4, in exactly that order: ask {@code coaching} whether a trainer is there, check the
 * per-session and per-month allowances, and only then ask {@code media} for a link. {@code media}
 * never learns that trainers exist, which is what stops
 * {@code coaching → user → media → coaching} from closing into a cycle.
 */
@Service
@RequiredArgsConstructor
public class WorkoutVideoService {

    private final WorkoutStore store;
    private final WorkoutAccessRules access;
    private final MediaPort media;
    private final com.fitness.configuration.properties.MediaProperties limits;
    private final Clock clock;

    @Transactional
    public MediaPort.MediaUploadTicket requestUpload(
            UUID workoutId, UUID setId, MediaPort.VideoUploadRequest request) {
        CurrentUser user = access.requireVerifiedUser();
        WorkoutSession session = store.loadTree(workoutId).orElseThrow(WorkoutErrors::sessionNotFound);
        access.requireWritable(session, user.userId());
        access.requireActiveTrainerFor(session.getUserId());

        WorkoutSet set = session.set(setId).orElseThrow(WorkoutErrors::setNotFound);
        requireWithinLimits(session, user.userId(), request);

        MediaPort.MediaUploadTicket ticket = media
                .requestVideoUpload(user.userId(), request)
                .orElseThrow(() -> new ConflictException(
                        ErrorCode.WORKOUT_VIDEO_UNAVAILABLE,
                        "Video storage is not available for this file"));
        set.attachVideo(UUID.randomUUID(), ticket.mediaFileId(), clock.instant());
        store.save(session);
        return ticket;
    }

    /** Step seven of docs/11 §11.4: the client reports success and the file becomes part of the set. */
    @Transactional
    public void confirmUpload(UUID workoutId, UUID setId, UUID mediaFileId) {
        CurrentUser user = access.requireVerifiedUser();
        WorkoutSession session = store.loadTree(workoutId).orElseThrow(WorkoutErrors::sessionNotFound);
        access.requireWritable(session, user.userId());
        WorkoutSet set = session.set(setId).orElseThrow(WorkoutErrors::setNotFound);

        WorkoutVideo video = set.videos().stream()
                .filter(candidate -> candidate.getMediaFileId().equals(mediaFileId))
                .findFirst()
                .orElseThrow(() -> new BadRequestException(
                        ErrorCode.WORKOUT_VIDEO_UNAVAILABLE, "No such upload was requested for this set"));
        if (!media.markUploaded(mediaFileId, user.userId())) {
            throw new ConflictException(
                    ErrorCode.WORKOUT_VIDEO_UNAVAILABLE, "Storage did not confirm the upload");
        }
        WorkoutErrors.run(() -> video.confirmUploaded(clock.instant()));
        store.save(session);
    }

    private void requireWithinLimits(
            WorkoutSession session, UUID userId, MediaPort.VideoUploadRequest request) {
        if (request.durationSec() > limits.videoMaxDurationSec()) {
            throw new BadRequestException(
                    ErrorCode.WORKOUT_VIDEO_LIMIT_REACHED,
                    "A video may be at most " + limits.videoMaxDurationSec() + " seconds long");
        }
        if (request.sizeBytes() > limits.videoMaxSizeBytes()) {
            throw new BadRequestException(
                    ErrorCode.WORKOUT_VIDEO_LIMIT_REACHED,
                    "The file is larger than the allowance of " + limits.videoMaxSizeMb() + " MB");
        }
        if (session.uploadedVideoCount() >= limits.videoPerWorkout()) {
            throw new ConflictException(
                    ErrorCode.WORKOUT_VIDEO_LIMIT_REACHED,
                    "At most " + limits.videoPerWorkout() + " videos per session");
        }
        Instant monthAgo = clock.instant().minus(30, ChronoUnit.DAYS);
        if (store.countVideosSince(userId, monthAgo) >= limits.videoPerMonth()) {
            throw new ConflictException(
                    ErrorCode.WORKOUT_VIDEO_LIMIT_REACHED,
                    "At most " + limits.videoPerMonth() + " videos per month");
        }
    }
}
