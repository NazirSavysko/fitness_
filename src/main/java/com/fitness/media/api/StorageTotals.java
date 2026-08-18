package com.fitness.media.api;

/**
 * How much storage is in use (docs/13 §13.1).
 *
 * <p>Two numbers and nothing else. An administrator sees the bill, not the files — docs/31 item 14
 * keeps them out of users' videos, and a method returning file records would put them one field
 * access away from a storage key.
 */
public record StorageTotals(long fileCount, long totalBytes) {

    public long totalMegabytes() {
        return totalBytes / (1024 * 1024);
    }
}
