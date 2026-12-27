package com.oritong.appliedautopsy.server;

import com.oritong.appliedautopsy.api.AutopsyReport;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bounded per-CPU / target result cache with automatic expiration and size cap
 * to prevent memory leaks. Holds zero strong references to AE2 CPU clusters or worlds.
 */
final class DiagnosticCache {
    static final int MAX_ENTRIES = 128;

    private final Map<CacheKey, CacheEntry> entries = new ConcurrentHashMap<>();

    static CacheKey keyOf(
        ResourceLocation dimensionId,
        @Nullable BlockPos boundsMin,
        @Nullable BlockPos boundsMax,
        int cpuFallbackHash,
        String normalizedTargetKeyId
    ) {
        long minPacked = boundsMin != null ? boundsMin.asLong() : 0L;
        long maxPacked = boundsMax != null ? boundsMax.asLong() : (long) cpuFallbackHash;
        return new CacheKey(dimensionId, minPacked, maxPacked, normalizedTargetKeyId);
    }

    @Nullable
    AutopsyReport getIfValid(CacheKey key, long nowMs) {
        CacheEntry entry = entries.get(key);
        if (entry == null) {
            return null;
        }
        if (nowMs >= entry.expiresAtMs()) {
            entries.remove(key, entry);
            return null;
        }
        return entry.report().withFromCache(true);
    }

    void put(CacheKey key, AutopsyReport report, int ttlSeconds, long nowMs) {
        if (ttlSeconds <= 0 || report == null) {
            return;
        }
        pruneExpired(nowMs);
        if (entries.size() >= MAX_ENTRIES) {
            evictOldest();
        }
        long expiresAt = nowMs + (ttlSeconds * 1000L);
        entries.put(key, new CacheEntry(report, expiresAt));
    }

    void clear() {
        entries.clear();
    }

    int size() {
        return entries.size();
    }

    private void pruneExpired(long nowMs) {
        entries.entrySet().removeIf(e -> nowMs >= e.getValue().expiresAtMs());
    }

    private void evictOldest() {
        while (entries.size() >= MAX_ENTRIES) {
            CacheKey oldest = entries.entrySet().stream()
                .min(Comparator.comparingLong(e -> e.getValue().expiresAtMs()))
                .map(Map.Entry::getKey)
                .orElse(null);
            if (oldest == null) {
                break;
            }
            entries.remove(oldest);
        }
    }

    record CacheKey(
        ResourceLocation dimensionId,
        long boundsMinPacked,
        long boundsMaxPacked,
        String normalizedTargetKeyId
    ) {
    }

    private record CacheEntry(AutopsyReport report, long expiresAtMs) {
    }
}
