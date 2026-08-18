package com.fitness.media.internal.storage;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/**
 * The object store, as this module needs it. One interface, one implementation
 * ({@link S3ObjectStore}), so moving between MinIO, SeaweedFS, Cloudflare R2 and AWS S3 is
 * configuration and nothing else.
 *
 * <p>Note what is missing: there is no method that reads or writes bytes. Not an omission — docs/11
 * §11.4 has the client talk to storage directly, and an interface that could stream a file would
 * eventually have somebody streaming a file.
 */
public interface ObjectStore {

    /**
     * A pre-signed PUT link.
     *
     * <p>{@code contentType}, {@code sizeBytes} and {@code metadata} are signed into it. The client
     * has to send exactly those headers or storage rejects the request itself — which is what turns
     * a declared size from a claim into a constraint.
     */
    String presignPut(
            String key, String contentType, long sizeBytes, Map<String, String> metadata, Duration ttl);

    String presignGet(String key, Duration ttl);

    /** What storage says is actually there. Empty when the object does not exist. */
    Optional<StoredObject> head(String key);

    /** Idempotent: deleting an object that is not there is a success, because the end state is right. */
    void delete(String key);

    /**
     * @param metadata the user metadata the object was uploaded with, keys lower-cased
     */
    record StoredObject(long sizeBytes, String contentType, Map<String, String> metadata) {

        public StoredObject {
            metadata = Map.copyOf(metadata);
        }
    }

    /** Storage could not be reached or refused for a reason that is ours to retry, not the caller's. */
    class ObjectStoreUnavailableException extends RuntimeException {

        public ObjectStoreUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
