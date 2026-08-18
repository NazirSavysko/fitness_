package com.fitness.media.internal.storage;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.FitnessApplication;
import com.fitness.media.api.MediaConfirmation;
import com.fitness.media.api.MediaFacade;
import com.fitness.media.api.MediaPurpose;
import com.fitness.media.api.MediaStatus;
import com.fitness.media.api.MediaUploadRequest;
import com.fitness.media.api.MediaUploadTicket;
import com.fitness.media.internal.repository.MediaStore;
import com.fitness.media.internal.service.MediaRetentionService;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MinIOContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;

/**
 * The part of this module that cannot be checked by reasoning about it.
 *
 * <p>Pre-signed links are a signature over a set of headers, and every interesting failure is a
 * mismatch between what was signed and what was sent. A stub store answers whatever it is told to,
 * which is exactly why it would pass while the real thing rejects the request — so the store here is
 * MinIO, and the bytes really travel over the link.
 *
 * <p><strong>Requires Docker.</strong> Without it the class is skipped rather than failed, in line
 * with the other integration tests in this repository.
 */
@SpringBootTest(
        classes = FitnessApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "app.auth.private-key-path=classpath:does-not-exist.pem",
                "app.auth.public-key-path=classpath:does-not-exist.pem"
        }
)
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class MediaStorageIntegrationTest {

    private static final String BUCKET = "fitness-media-test";
    private static final UUID OWNER = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID STRANGER = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.10-alpine")
            .withDatabaseName("fitness")
            .withUsername("fitness")
            .withPassword("fitness-test-password");

    @Container
    private static final MinIOContainer MINIO = new MinIOContainer("minio/minio:RELEASE.2025-04-22T22-12-26Z")
            .withUserName("test-access-key")
            .withPassword("test-secret-key");

    @DynamicPropertySource
    static void containerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.docker.compose.enabled", () -> false);
        // Moving storage is these values and nothing else (docs/28 §28.6).
        registry.add("app.storage.endpoint", MINIO::getS3URL);
        registry.add("app.storage.bucket", () -> BUCKET);
        registry.add("app.storage.access-key", MINIO::getUserName);
        registry.add("app.storage.secret-key", MINIO::getPassword);
        registry.add("app.storage.path-style", () -> true);
    }

    @Autowired
    private MediaFacade media;

    @Autowired
    private MediaStore store;

    @Autowired
    private ObjectStore objects;

    @Autowired
    private MediaRetentionService retention;

    @Autowired
    private S3Client s3;

    private void ensureBucket() {
        try {
            s3.createBucket(CreateBucketRequest.builder().bucket(BUCKET).build());
        } catch (RuntimeException alreadyThere) {
            // Created by an earlier test in the class; the end state is what matters.
        }
    }

    /** §11 test 1: a link is issued and the file actually uploads through it. */
    @Test
    void aPreSignedLinkAcceptsTheFileItWasIssuedFor() throws Exception {
        ensureBucket();
        byte[] content = videoBytes(2048);
        MediaUploadTicket ticket = requestVideo(content.length, 30);

        int status = upload(ticket.uploadUrl(), content, "video/mp4", 30);

        assertThat(status).isBetween(200, 204);
        assertThat(media.confirmUpload(ticket.mediaFileId(), OWNER))
                .isInstanceOf(MediaConfirmation.Confirmed.class);
    }

    /**
     * §11 test 2. The client declares one size and uploads another; storage refuses the PUT outright,
     * because the length is part of what was signed. Nothing is left behind to confirm.
     */
    @Test
    void storageRefusesAnUploadThatIsNotTheSizeThatWasSigned() throws Exception {
        ensureBucket();
        MediaUploadTicket ticket = requestVideo(1024, 30);

        int status = upload(ticket.uploadUrl(), videoBytes(8192), "video/mp4", 30);

        assertThat(status)
                .as("a signed content length is a constraint, not a hint")
                .isGreaterThanOrEqualTo(400);
        assertThat(media.confirmUpload(ticket.mediaFileId(), OWNER))
                .isInstanceOfSatisfying(MediaConfirmation.Rejected.class, rejected ->
                        assertThat(rejected.reason())
                                .isEqualTo(MediaConfirmation.Reason.OBJECT_MISSING));
    }

    /**
     * §11 test 3: the duration is read back from the stored object rather than from the request.
     *
     * <p>The value is on the object because it was signed into the link — a client that alters the
     * header gets a signature failure, which is what makes the value read here trustworthy.
     */
    @Test
    void theDurationIsReadFromTheStoredObject() throws Exception {
        ensureBucket();
        byte[] content = videoBytes(4096);
        MediaUploadTicket ticket = requestVideo(content.length, 47);
        upload(ticket.uploadUrl(), content, "video/mp4", 47);

        MediaConfirmation confirmation = media.confirmUpload(ticket.mediaFileId(), OWNER);

        assertThat(confirmation).isInstanceOfSatisfying(MediaConfirmation.Confirmed.class, confirmed ->
                assertThat(confirmed.file().durationSec()).isEqualTo(47));
        String key = store.findById(ticket.mediaFileId()).orElseThrow().getStorageKey();
        assertThat(objects.head(key).orElseThrow().metadata())
                .containsEntry("duration-sec", "47");
    }

    /** A client that sends a different duration than the one signed cannot get the object stored. */
    @Test
    void alteringTheSignedDurationBreaksTheUpload() throws Exception {
        ensureBucket();
        byte[] content = videoBytes(2048);
        MediaUploadTicket ticket = requestVideo(content.length, 30);

        int status = upload(ticket.uploadUrl(), content, "video/mp4", 600);

        assertThat(status).isGreaterThanOrEqualTo(400);
    }

    /** §11 test 4: each limit refuses on its own, and refusing means no link and no record. */
    @Test
    void eachLimitRefusesBeforeAnyLinkIsIssued() {
        assertThat(media.requestUpload(
                        OWNER, MediaUploadRequest.video("video/mp4", 200L * 1024 * 1024, 30)))
                .as("over the size allowance")
                .isEmpty();
        assertThat(media.requestUpload(OWNER, MediaUploadRequest.video("video/mp4", 1024, 600)))
                .as("over the duration allowance")
                .isEmpty();
        assertThat(media.requestUpload(OWNER, MediaUploadRequest.video("video/x-matroska", 1024, 30)))
                .as("a format outside the allowed list")
                .isEmpty();
    }

    /** §11 test 6: ownership is the whole permission, and a stranger is told nothing exists. */
    @Test
    void aNonOwnerCannotGetALinkFromThisModule() throws Exception {
        ensureBucket();
        byte[] content = videoBytes(2048);
        MediaUploadTicket ticket = requestVideo(content.length, 30);
        upload(ticket.uploadUrl(), content, "video/mp4", 30);
        media.confirmUpload(ticket.mediaFileId(), OWNER);

        assertThat(media.viewLink(ticket.mediaFileId(), OWNER)).isPresent();
        assertThat(media.viewLink(ticket.mediaFileId(), STRANGER)).isEmpty();
        assertThat(media.isUploaded(ticket.mediaFileId(), STRANGER)).isFalse();
    }

    /** A view link really does fetch the object, so the signing is right and not merely plausible. */
    @Test
    void aViewLinkFetchesTheStoredBytes() throws Exception {
        ensureBucket();
        byte[] content = videoBytes(3072);
        MediaUploadTicket ticket = requestVideo(content.length, 30);
        upload(ticket.uploadUrl(), content, "video/mp4", 30);
        media.confirmUpload(ticket.mediaFileId(), OWNER);

        String url = media.viewLink(ticket.mediaFileId(), OWNER).orElseThrow().url();
        HttpResponse<byte[]> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(url)).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(content);
    }

    /**
     * §11 test 7: links expire. Signed for a second here rather than the configured fifteen minutes,
     * because the property under test is that the signature carries an expiry at all.
     */
    @Test
    void aLinkStopsWorkingWhenItExpires() throws Exception {
        ensureBucket();
        byte[] content = videoBytes(1024);
        MediaUploadTicket ticket = requestVideo(content.length, 30);
        upload(ticket.uploadUrl(), content, "video/mp4", 30);
        media.confirmUpload(ticket.mediaFileId(), OWNER);
        String key = store.findById(ticket.mediaFileId()).orElseThrow().getStorageKey();

        String shortLived = objects.presignGet(key, Duration.ofSeconds(1));
        Thread.sleep(2_500);
        HttpResponse<byte[]> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(shortLived)).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());

        assertThat(response.statusCode())
                .as("an expired signature must not still fetch the file")
                .isGreaterThanOrEqualTo(400);
    }

    /** §11 test 13: an expired video leaves the store, and the record stays to say so. */
    @Test
    void anExpiredVideoIsDeletedFromTheStore() throws Exception {
        ensureBucket();
        byte[] content = videoBytes(2048);
        MediaUploadTicket ticket = requestVideo(content.length, 30);
        upload(ticket.uploadUrl(), content, "video/mp4", 30);
        media.confirmUpload(ticket.mediaFileId(), OWNER);

        String key = store.findById(ticket.mediaFileId()).orElseThrow().getStorageKey();
        assertThat(objects.head(key)).isPresent();
        expireNow(ticket.mediaFileId());

        assertThat(retention.deleteExpired()).isGreaterThanOrEqualTo(1);

        assertThat(objects.head(key)).isEmpty();
        assertThat(store.findById(ticket.mediaFileId()).orElseThrow().getStatus())
                .isEqualTo(MediaStatus.DELETED);
        // §11 test 16: a second run finds nothing left to do.
        assertThat(retention.deleteExpired()).isZero();
    }

    /**
     * §11 test 15: a link that was used but never confirmed still put bytes in the bucket. That is the
     * leak nobody notices for a year, and this is the job that closes it.
     */
    @Test
    void anAbandonedUploadTakesItsObjectWithIt() throws Exception {
        ensureBucket();
        byte[] content = videoBytes(2048);
        MediaUploadTicket ticket = requestVideo(content.length, 30);
        upload(ticket.uploadUrl(), content, "video/mp4", 30);
        String key = store.findById(ticket.mediaFileId()).orElseThrow().getStorageKey();
        assertThat(objects.head(key)).as("the bytes are there, unconfirmed").isPresent();

        ageOutPendingUpload(ticket.mediaFileId());

        assertThat(retention.deleteAbandonedUploads()).isGreaterThanOrEqualTo(1);
        assertThat(objects.head(key)).isEmpty();
        assertThat(retention.deleteAbandonedUploads()).isZero();
    }

    /**
     * §11 test 17: deleting an account removes its files from the store, not only from the table.
     *
     * <p>And the record goes with them. This used to assert a surviving {@code DELETED} row, which
     * is right for a file that merely expired — a session can still say "video deleted" — but wrong
     * for an erased account: docs/21 §21.1 lists "all the owner's files" with no exception, there is
     * no session left to say it to, and a row keyed to the owner is exactly the leftover
     * AccountDeletionIntegrationTest hunts for.
     */
    @Test
    void deletingAnAccountRemovesItsObjectsAndItsRecords() throws Exception {
        ensureBucket();
        byte[] content = videoBytes(2048);
        MediaUploadTicket ticket = requestVideo(content.length, 30);
        upload(ticket.uploadUrl(), content, "video/mp4", 30);
        media.confirmUpload(ticket.mediaFileId(), OWNER);
        String key = store.findById(ticket.mediaFileId()).orElseThrow().getStorageKey();

        retention.deleteEverythingOwnedBy(OWNER);

        assertThat(objects.head(key)).isEmpty();
        assertThat(store.findById(ticket.mediaFileId())).isEmpty();
    }

    private MediaUploadTicket requestVideo(int sizeBytes, int durationSec) {
        return media.requestUpload(
                        OWNER, MediaUploadRequest.video("video/mp4", sizeBytes, durationSec))
                .orElseThrow(() -> new IllegalStateException("the request should have been accepted"));
    }

    /**
     * Pushes the bytes over the pre-signed link, sending exactly the headers that were signed. This is
     * what a phone does; the application server is not involved.
     */
    private static int upload(String url, byte[] content, String contentType, int durationSec)
            throws IOException, InterruptedException {
        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(url))
                        .header("Content-Type", contentType)
                        .header("x-amz-meta-duration-sec", Integer.toString(durationSec))
                        .PUT(HttpRequest.BodyPublishers.ofByteArray(content))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        return response.statusCode();
    }

    private static byte[] videoBytes(int length) {
        byte[] content = new byte[length];
        for (int index = 0; index < length; index++) {
            content[index] = (byte) (index % 251);
        }
        return content;
    }

    /** Brings the retention deadline forward instead of waiting ninety days. */
    private void expireNow(UUID mediaFileId) {
        jdbc("UPDATE media_data.media_file SET expires_at = now() - interval '1 day' WHERE id = ?",
                mediaFileId);
    }

    private void ageOutPendingUpload(UUID mediaFileId) {
        jdbc("UPDATE media_data.media_file SET created_at = now() - interval '3 days' WHERE id = ?",
                mediaFileId);
    }

    @Autowired
    private javax.sql.DataSource dataSource;

    private void jdbc(String sql, UUID id) {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement(sql)) {
            statement.setObject(1, id);
            statement.executeUpdate();
        } catch (java.sql.SQLException failure) {
            throw new IllegalStateException(failure);
        }
    }

}
