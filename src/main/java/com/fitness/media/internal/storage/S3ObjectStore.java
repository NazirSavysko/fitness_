package com.fitness.media.internal.storage;

import com.fitness.configuration.properties.StorageProperties;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.awscore.exception.AwsServiceException;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * The one implementation. Everything S3-shaped is in this class, so the rest of the module talks
 * about keys and sizes and never about buckets or signatures.
 *
 * <p>A missing object and an unreachable store are carefully different. The first is an answer —
 * "nothing was uploaded" — and the second is our problem, raised as
 * {@link ObjectStoreUnavailableException} so no decision is taken on incomplete information. Treating
 * a network blip as "the object is not there" is how a confirmed upload gets thrown away.
 */
@Slf4j
public class S3ObjectStore implements ObjectStore {

    private final S3Client client;
    private final S3Presigner presigner;
    private final String bucket;

    public S3ObjectStore(S3Client client, S3Presigner presigner, StorageProperties storage) {
        this.client = client;
        this.presigner = presigner;
        this.bucket = storage.bucket();
    }

    /**
     * The size and the metadata are part of the signature. A client that declares sixty seconds and
     * five megabytes and then pushes ten minutes and five hundred megabytes does not get a database
     * row to argue about — storage refuses the PUT.
     */
    @Override
    public String presignPut(
            String key, String contentType, long sizeBytes, Map<String, String> metadata, Duration ttl) {
        PutObjectRequest put = PutObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .contentType(contentType)
                .contentLength(sizeBytes)
                .metadata(Map.copyOf(metadata))
                .build();
        try {
            return presigner.presignPutObject(PutObjectPresignRequest.builder()
                            .signatureDuration(ttl)
                            .putObjectRequest(put)
                            .build())
                    .url()
                    .toExternalForm();
        } catch (SdkException failure) {
            throw unavailable("issue an upload link", failure);
        }
    }

    @Override
    public String presignGet(String key, Duration ttl) {
        GetObjectRequest get = GetObjectRequest.builder().bucket(bucket).key(key).build();
        try {
            return presigner.presignGetObject(GetObjectPresignRequest.builder()
                            .signatureDuration(ttl)
                            .getObjectRequest(get)
                            .build())
                    .url()
                    .toExternalForm();
        } catch (SdkException failure) {
            throw unavailable("issue a view link", failure);
        }
    }

    @Override
    public Optional<StoredObject> head(String key) {
        try {
            HeadObjectResponse response = client.headObject(
                    HeadObjectRequest.builder().bucket(bucket).key(key).build());
            return Optional.of(new StoredObject(
                    response.contentLength() == null ? 0L : response.contentLength(),
                    response.contentType() == null ? "" : response.contentType(),
                    lowerCaseKeys(response.metadata())));
        } catch (NoSuchKeyException absent) {
            return Optional.empty();
        } catch (AwsServiceException failure) {
            // A 404 can also arrive as a plain service exception depending on the implementation.
            if (failure.statusCode() == 404) {
                return Optional.empty();
            }
            throw unavailable("read the stored object", failure);
        } catch (SdkException failure) {
            throw unavailable("read the stored object", failure);
        }
    }

    @Override
    public void delete(String key) {
        try {
            client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
        } catch (NoSuchKeyException alreadyGone) {
            log.debug("Object {} was already absent from the store", key);
        } catch (SdkException failure) {
            throw unavailable("delete the stored object", failure);
        }
    }

    private static Map<String, String> lowerCaseKeys(Map<String, String> metadata) {
        Map<String, String> lowered = new LinkedHashMap<>(metadata.size());
        metadata.forEach((name, value) -> lowered.put(name.toLowerCase(Locale.ROOT), value));
        return lowered;
    }

    /** The bucket name is deliberately absent from the message: it is configuration, not a secret to leak. */
    private static ObjectStoreUnavailableException unavailable(String attempt, SdkException cause) {
        return new ObjectStoreUnavailableException("Could not " + attempt, cause);
    }
}
