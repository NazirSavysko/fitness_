package com.fitness.media.internal.service;

import com.fitness.media.internal.storage.ObjectStore;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * An in-memory stand-in for the object store, used only for the states a real container cannot be
 * talked into: an unreachable store, and an object whose stored size disagrees with what was
 * declared.
 *
 * <p>The brief is right that a mocked store is the wrong tool for pre-signed links, and those are
 * exercised against MinIO in {@code MediaStorageIntegrationTest}. What is here is the failure
 * handling — the branches that decide whether a refusal deletes the object, and whether a network
 * blip is allowed to look like "nothing was uploaded". Those cannot be produced by a container that
 * is working correctly, and they are the ones that lose somebody's video when they are wrong.
 */
class FakeObjectStore implements ObjectStore {

    private final Map<String, StoredObject> objects = new HashMap<>();
    private boolean reachable = true;
    private int deletions;

    void put(String key, long sizeBytes, String contentType, Map<String, String> metadata) {
        objects.put(key, new StoredObject(sizeBytes, contentType, metadata));
    }

    void unreachable() {
        reachable = false;
    }

    boolean holds(String key) {
        return objects.containsKey(key);
    }

    int deletions() {
        return deletions;
    }

    @Override
    public String presignPut(
            String key, String contentType, long sizeBytes, Map<String, String> metadata, Duration ttl) {
        requireReachable("issue an upload link");
        return "https://store.test/" + key + "?signed";
    }

    @Override
    public String presignGet(String key, Duration ttl) {
        requireReachable("issue a view link");
        return "https://store.test/" + key + "?signed-get";
    }

    @Override
    public Optional<StoredObject> head(String key) {
        requireReachable("read the stored object");
        return Optional.ofNullable(objects.get(key));
    }

    @Override
    public void delete(String key) {
        requireReachable("delete the stored object");
        deletions++;
        objects.remove(key);
    }

    private void requireReachable(String attempt) {
        if (!reachable) {
            throw new ObjectStoreUnavailableException(
                    "Could not " + attempt, new IllegalStateException("test double is offline"));
        }
    }
}
