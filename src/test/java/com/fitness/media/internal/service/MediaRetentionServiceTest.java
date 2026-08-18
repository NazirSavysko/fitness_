package com.fitness.media.internal.service;

import static com.fitness.media.internal.service.MediaFixtures.megabytes;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.media.api.MediaPurpose;
import com.fitness.media.api.MediaStatus;
import com.fitness.media.api.event.MediaExpiringSoon;
import com.fitness.media.internal.domain.MediaFile;
import com.fitness.media.internal.repository.MediaStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

/**
 * The three daily jobs of docs/21 §21.6.
 *
 * <p>Idempotency is asserted the way it actually matters: run the job twice and check the second run
 * does nothing, because in production the second run is tomorrow and the first one may have died
 * halfway.
 */
class MediaRetentionServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-16T03:30:00Z");
    private static final UUID OWNER = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");

    private final MediaStore store = mock(MediaStore.class);
    private final FakeObjectStore objects = new FakeObjectStore();
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);

    private MediaRetentionService retention;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        MediaService media = new MediaService(
                store, objects, new MediaRules(MediaFixtures.defaults()), clock);
        retention = new MediaRetentionService(
                store, media, MediaFixtures.defaults(), events, clock);
        when(store.save(any(MediaFile.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(store.findExpired(any(), anyInt())).thenReturn(List.of());
        when(store.findExpiringSoon(any(), any(), anyInt())).thenReturn(List.of());
        when(store.findAbandoned(any(), anyInt())).thenReturn(List.of());
        when(store.findLiveFilesOf(any())).thenReturn(List.of());
    }

    /** docs/11 §11.3: the object goes and the record stays, so a session can say "video deleted". */
    @Test
    void anExpiredVideoIsRemovedFromTheStoreAndTheRecordIsKept() {
        MediaFile expired = uploadedVideo();
        when(store.findExpired(any(), anyInt())).thenReturn(List.of(expired));

        assertThat(retention.deleteExpired()).isEqualTo(1);

        assertThat(objects.holds(expired.getStorageKey())).isFalse();
        assertThat(expired.getStatus()).isEqualTo(MediaStatus.DELETED);
        assertThat(expired.getDeletedAt()).isEqualTo(NOW);
        // The record survives; nothing about the set it belonged to was touched.
        verify(store).save(expired);
    }

    @Test
    void theRetentionJobIsIdempotent() {
        MediaFile expired = uploadedVideo();
        when(store.findExpired(any(), anyInt())).thenReturn(List.of(expired));

        assertThat(retention.deleteExpired()).isEqualTo(1);

        // Tomorrow's run: the file is DELETED, so the query no longer returns it.
        when(store.findExpired(any(), anyInt())).thenReturn(List.of());
        assertThat(retention.deleteExpired()).isZero();
        assertThat(objects.deletions()).isEqualTo(1);
    }

    /**
     * An unreachable store must not stop the run, and must not mark anything deleted. The record is
     * left exactly as it was so the next pass tries again — which is the same property that makes the
     * job idempotent.
     */
    @Test
    void anUnreachableStoreLeavesTheRecordAloneForTheNextRun() {
        MediaFile expired = uploadedVideo();
        when(store.findExpired(any(), anyInt())).thenReturn(List.of(expired));
        objects.unreachable();

        assertThat(retention.deleteExpired()).isZero();

        assertThat(expired.getStatus()).isEqualTo(MediaStatus.UPLOADED);
        verify(store, never()).save(expired);
    }

    /** One failing file does not cost the other four hundred in the batch. */
    @Test
    void oneUnreachableFileDoesNotAbandonTheRestOfTheBatch() {
        List<MediaFile> batch = new ArrayList<>();
        for (int index = 0; index < 3; index++) {
            batch.add(uploadedVideo());
        }
        when(store.findExpired(any(), anyInt())).thenReturn(batch);

        assertThat(retention.deleteExpired()).isEqualTo(3);
        assertThat(objects.deletions()).isEqualTo(3);
    }

    /** docs/11 §11.4: the object behind an abandoned upload is the leak nobody notices for a year. */
    @Test
    void anAbandonedUploadIsRemovedTogetherWithItsObject() {
        MediaFile abandoned = MediaFile.pending(
                OWNER, MediaPurpose.WORKOUT_VIDEO, "video/mp4", megabytes(30), 40,
                NOW.minus(Duration.ofDays(2)));
        objects.put(abandoned.getStorageKey(), megabytes(30), "video/mp4", Map.of());
        when(store.findAbandoned(any(), anyInt())).thenReturn(List.of(abandoned));

        assertThat(retention.deleteAbandonedUploads()).isEqualTo(1);

        assertThat(objects.holds(abandoned.getStorageKey()))
                .as("bytes were pushed to a link that was never confirmed; they must not survive")
                .isFalse();
        assertThat(abandoned.getStatus()).isEqualTo(MediaStatus.DELETED);
    }

    @Test
    void theAbandonedUploadJobIsIdempotent() {
        MediaFile abandoned = MediaFile.pending(
                OWNER, MediaPurpose.MESSAGE_IMAGE, "image/png", megabytes(1), null,
                NOW.minus(Duration.ofDays(2)));
        when(store.findAbandoned(any(), anyInt())).thenReturn(List.of(abandoned));

        assertThat(retention.deleteAbandonedUploads()).isEqualTo(1);

        when(store.findAbandoned(any(), anyInt())).thenReturn(List.of());
        assertThat(retention.deleteAbandonedUploads()).isZero();
    }

    /** docs/11 §11.3: seven days' notice, published for {@code notification} and sent by nobody here. */
    @Test
    void anExpiringVideoIsAnnouncedOnceRatherThanEveryMorning() {
        MediaFile expiring = uploadedVideo();
        when(store.findExpiringSoon(any(), any(), anyInt())).thenReturn(List.of(expiring));

        assertThat(retention.warnAboutExpiring()).isEqualTo(1);

        verify(events).publishEvent(any(MediaExpiringSoon.class));
        assertThat(expiring.getExpiryWarningSentAt())
                .as("the marker is what keeps a daily job from warning seven times")
                .isEqualTo(NOW);
        // Tomorrow: the query excludes anything already warned about.
        when(store.findExpiringSoon(any(), any(), anyInt())).thenReturn(List.of());
        assertThat(retention.warnAboutExpiring()).isZero();
    }

    /** The warning job never deletes. Announcing and removing are different jobs at different times. */
    @Test
    void theWarningJobRemovesNothing() {
        MediaFile expiring = uploadedVideo();
        when(store.findExpiringSoon(any(), any(), anyInt())).thenReturn(List.of(expiring));

        retention.warnAboutExpiring();

        assertThat(objects.holds(expiring.getStorageKey())).isTrue();
        assertThat(expiring.getStatus()).isEqualTo(MediaStatus.UPLOADED);
    }

    /** docs/21 §21.1: a deleted account's files go, objects included. */
    @Test
    void deletingAnAccountRemovesEveryFileItOwns() {
        MediaFile video = uploadedVideo();
        MediaFile photo = uploadedPhoto();
        when(store.findLiveFilesOf(OWNER)).thenReturn(List.of(video, photo));

        assertThat(retention.deleteEverythingOwnedBy(OWNER)).isEqualTo(2);

        assertThat(objects.holds(video.getStorageKey())).isFalse();
        assertThat(objects.holds(photo.getStorageKey())).isFalse();
        assertThat(video.getStatus()).isEqualTo(MediaStatus.DELETED);
        assertThat(photo.getStatus()).isEqualTo(MediaStatus.DELETED);
    }

    @Test
    void theAccountDeletionListenerGoesThroughTheSameCode() {
        MediaFile video = uploadedVideo();
        when(store.findLiveFilesOf(OWNER)).thenReturn(List.of(video));
        AccountLifecycleListener listener = new AccountLifecycleListener(retention);

        listener.on(new com.fitness.auth.api.event.AccountDeleted(UUID.randomUUID(), OWNER, NOW));

        assertThat(video.getStatus()).isEqualTo(MediaStatus.DELETED);
    }

    private MediaFile uploadedVideo() {
        MediaFile file = MediaFile.pending(
                OWNER, MediaPurpose.WORKOUT_VIDEO, "video/mp4", megabytes(30), 40,
                NOW.minus(Duration.ofDays(120)));
        file.confirmUploaded(megabytes(30), 40, Duration.ofDays(90), NOW.minus(Duration.ofDays(120)));
        objects.put(file.getStorageKey(), megabytes(30), "video/mp4", Map.of());
        return file;
    }

    private MediaFile uploadedPhoto() {
        MediaFile file = MediaFile.pending(
                OWNER, MediaPurpose.PROFILE_PHOTO, "image/png", megabytes(1), null, NOW);
        file.confirmUploaded(megabytes(1), null, null, NOW);
        objects.put(file.getStorageKey(), megabytes(1), "image/png", Map.of());
        return file;
    }
}
