package com.fitness.media.internal.service;

import static com.fitness.media.internal.service.MediaFixtures.megabytes;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fitness.media.api.MediaConfirmation;
import com.fitness.media.api.MediaPurpose;
import com.fitness.media.api.MediaStatus;
import com.fitness.media.api.MediaUploadRequest;
import com.fitness.media.internal.domain.MediaFile;
import com.fitness.media.internal.repository.MediaStore;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The only place a client's claims meet reality (§4 of the brief: do not trust the declared size).
 *
 * <p>Each of these decides whether somebody's upload is kept, thrown away, or left alone for a retry
 * — and the third is the one that is easy to get wrong. A store that cannot be reached must not be
 * read as "nothing was uploaded", because that answer deletes a video that is sitting there.
 */
class MediaConfirmationTest {

    private static final Instant NOW = Instant.parse("2026-08-16T09:00:00Z");
    private static final UUID OWNER = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID STRANGER = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");

    private final MediaStore store = mock(MediaStore.class);
    private final FakeObjectStore objects = new FakeObjectStore();

    private MediaService media;

    @BeforeEach
    void setUp() {
        media = new MediaService(
                store, objects, new MediaRules(MediaFixtures.defaults()),
                Clock.fixed(NOW, ZoneOffset.UTC));
        when(store.save(any(MediaFile.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void aVideoWhoseStoredSizeMatchesIsConfirmedAndGetsAnExpiry() {
        MediaFile file = pendingVideo(megabytes(20), 42);
        objects.put(file.getStorageKey(), megabytes(20), "video/mp4",
                Map.of(UploadMetadata.DURATION_SECONDS, "42"));

        MediaConfirmation confirmation = media.confirmUpload(file.getId(), OWNER);

        assertThat(confirmation).isInstanceOf(MediaConfirmation.Confirmed.class);
        assertThat(file.getStatus()).isEqualTo(MediaStatus.UPLOADED);
        assertThat(file.getUploadedAt()).isEqualTo(NOW);
        assertThat(file.getDurationSec()).isEqualTo(42);
        // docs/11 §11.3: ninety days by default, counted from the moment it landed.
        assertThat(file.getExpiresAt()).isEqualTo(NOW.plus(java.time.Duration.ofDays(90)));
    }

    /** §4: a client can claim five megabytes and upload five hundred. The store has the last word. */
    @Test
    void aSizeMismatchIsRefusedAndTheObjectIsDeleted() {
        MediaFile file = pendingVideo(megabytes(5), 30);
        objects.put(file.getStorageKey(), megabytes(500), "video/mp4",
                Map.of(UploadMetadata.DURATION_SECONDS, "30"));

        MediaConfirmation confirmation = media.confirmUpload(file.getId(), OWNER);

        assertThat(confirmation).isInstanceOfSatisfying(MediaConfirmation.Rejected.class, rejected ->
                assertThat(rejected.reason()).isEqualTo(MediaConfirmation.Reason.SIZE_MISMATCH));
        assertThat(objects.holds(file.getStorageKey()))
                .as("a refused upload must not stay in the bucket")
                .isFalse();
        assertThat(file.getStatus()).isEqualTo(MediaStatus.DELETED);
    }

    /**
     * The duration is read back from the stored object rather than taken from the request. A video
     * whose length cannot be established is refused: an unknown length might be an hour.
     */
    @Test
    void aVideoWithNoDurationOnTheStoredObjectIsRefused() {
        MediaFile file = pendingVideo(megabytes(20), 42);
        objects.put(file.getStorageKey(), megabytes(20), "video/mp4", Map.of());

        MediaConfirmation confirmation = media.confirmUpload(file.getId(), OWNER);

        assertThat(confirmation).isInstanceOfSatisfying(MediaConfirmation.Rejected.class, rejected ->
                assertThat(rejected.reason())
                        .isEqualTo(MediaConfirmation.Reason.DURATION_UNVERIFIED));
        assertThat(objects.holds(file.getStorageKey())).isFalse();
    }

    /** The value on the object is checked against the limit, not merely against the request. */
    @Test
    void aStoredDurationOverTheLimitIsRefusedEvenWhenTheRequestWasHonest() {
        MediaFile file = pendingVideo(megabytes(20), 42);
        objects.put(file.getStorageKey(), megabytes(20), "video/mp4",
                Map.of(UploadMetadata.DURATION_SECONDS, "600"));

        assertThat(media.confirmUpload(file.getId(), OWNER))
                .isInstanceOfSatisfying(MediaConfirmation.Rejected.class, rejected ->
                        assertThat(rejected.reason())
                                .isEqualTo(MediaConfirmation.Reason.DURATION_UNVERIFIED));
    }

    @Test
    void anUploadThatNeverHappenedIsRefusedWithoutDeletingAnything() {
        MediaFile file = pendingVideo(megabytes(20), 42);

        MediaConfirmation confirmation = media.confirmUpload(file.getId(), OWNER);

        assertThat(confirmation).isInstanceOfSatisfying(MediaConfirmation.Rejected.class, rejected ->
                assertThat(rejected.reason()).isEqualTo(MediaConfirmation.Reason.OBJECT_MISSING));
        assertThat(file.getStatus())
                .as("the record stays pending so the client may retry; cleanup tidies it after a day")
                .isEqualTo(MediaStatus.PENDING_UPLOAD);
        assertThat(objects.deletions()).isZero();
    }

    /**
     * The important one. An unreachable store decides nothing: the record stays pending, the object
     * — whatever is there — is untouched, and the client may try again.
     */
    @Test
    void anUnreachableStoreDecidesNothing() {
        MediaFile file = pendingVideo(megabytes(20), 42);
        objects.put(file.getStorageKey(), megabytes(20), "video/mp4",
                Map.of(UploadMetadata.DURATION_SECONDS, "42"));
        objects.unreachable();

        MediaConfirmation confirmation = media.confirmUpload(file.getId(), OWNER);

        assertThat(confirmation).isInstanceOfSatisfying(MediaConfirmation.Rejected.class, rejected ->
                assertThat(rejected.reason())
                        .isEqualTo(MediaConfirmation.Reason.STORAGE_UNAVAILABLE));
        assertThat(file.getStatus()).isEqualTo(MediaStatus.PENDING_UPLOAD);
        assertThat(objects.deletions()).isZero();
    }

    /** A client that retries a successful confirmation gets the same yes, not an error. */
    @Test
    void confirmingTwiceIsNotAnError() {
        MediaFile file = pendingVideo(megabytes(20), 42);
        objects.put(file.getStorageKey(), megabytes(20), "video/mp4",
                Map.of(UploadMetadata.DURATION_SECONDS, "42"));

        assertThat(media.confirmUpload(file.getId(), OWNER))
                .isInstanceOf(MediaConfirmation.Confirmed.class);
        assertThat(media.confirmUpload(file.getId(), OWNER))
                .isInstanceOf(MediaConfirmation.AlreadyConfirmed.class);
    }

    /** Ownership is the whole of the permission here, and a stranger is told nothing exists. */
    @Test
    void somebodyElsesFileIsReportedAsAbsentRatherThanForbidden() {
        MediaFile file = pendingVideo(megabytes(20), 42);
        when(store.findOwnedBy(file.getId(), STRANGER)).thenReturn(Optional.empty());

        assertThat(media.confirmUpload(file.getId(), STRANGER))
                .isInstanceOfSatisfying(MediaConfirmation.Rejected.class, rejected ->
                        assertThat(rejected.reason()).isEqualTo(MediaConfirmation.Reason.NOT_FOUND));
    }

    @Test
    void anImageNeedsNoDurationOnTheStoredObjectAndNeverExpires() {
        MediaFile file = MediaFile.pending(
                OWNER, MediaPurpose.PROFILE_PHOTO, "image/png", megabytes(2), null, NOW);
        when(store.findOwnedBy(file.getId(), OWNER)).thenReturn(Optional.of(file));
        objects.put(file.getStorageKey(), megabytes(2), "image/png", Map.of());

        assertThat(media.confirmUpload(file.getId(), OWNER))
                .isInstanceOf(MediaConfirmation.Confirmed.class);
        assertThat(file.getDurationSec()).isNull();
        assertThat(file.getExpiresAt()).isNull();
    }

    /** A refused upload never gets a link, and never gets a row either. */
    @Test
    void anUploadRefusedByTheLimitsIsNeverRecorded() {
        assertThat(media.requestUpload(
                        OWNER, MediaUploadRequest.video("video/mp4", megabytes(500), 42)))
                .isEmpty();
        org.mockito.Mockito.verify(store, org.mockito.Mockito.never()).save(any(MediaFile.class));
    }

    /** There is no permanent link anywhere: every view link carries the moment it dies. */
    @Test
    void aViewLinkIsAlwaysTimeLimited() {
        MediaFile file = pendingVideo(megabytes(20), 42);
        objects.put(file.getStorageKey(), megabytes(20), "video/mp4",
                Map.of(UploadMetadata.DURATION_SECONDS, "42"));
        media.confirmUpload(file.getId(), OWNER);

        assertThat(media.viewLink(file.getId(), OWNER))
                .get()
                .satisfies(link -> assertThat(link.expiresAt())
                        .isEqualTo(NOW.plus(java.time.Duration.ofMinutes(15))));
    }

    /** A deleted video answers "gone" rather than handing out a link to an object that is not there. */
    @Test
    void aDeletedFileHasNoViewLink() {
        MediaFile file = pendingVideo(megabytes(20), 42);
        objects.put(file.getStorageKey(), megabytes(20), "video/mp4",
                Map.of(UploadMetadata.DURATION_SECONDS, "42"));
        media.confirmUpload(file.getId(), OWNER);

        media.delete(file.getId(), OWNER);

        assertThat(media.viewLink(file.getId(), OWNER)).isEmpty();
        assertThat(file.getStatus()).isEqualTo(MediaStatus.DELETED);
        assertThat(objects.holds(file.getStorageKey())).isFalse();
    }

    private MediaFile pendingVideo(long sizeBytes, int durationSec) {
        MediaFile file = MediaFile.pending(
                OWNER, MediaPurpose.WORKOUT_VIDEO, "video/mp4", sizeBytes, durationSec, NOW);
        when(store.findOwnedBy(file.getId(), OWNER)).thenReturn(Optional.of(file));
        return file;
    }
}
