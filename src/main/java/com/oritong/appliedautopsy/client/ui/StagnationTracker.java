package com.oritong.appliedautopsy.client.ui;

import appeng.api.stacks.AEKey;
import appeng.menu.me.crafting.CraftingStatus;
import appeng.menu.me.crafting.CraftingStatusEntry;
import com.oritong.appliedautopsy.api.AutopsyConfig;
import com.oritong.appliedautopsy.api.AutopsyReport;
import com.oritong.appliedautopsy.api.AutopsySeverity;
import net.minecraft.Util;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Client-side 1-second snapshot tracker for active AE2 crafting entries.
 *
 * <p>Compares {@code activeAmount + pendingAmount} per {@link AEKey} once per second.
 * When an entry with remaining work shows zero change for at least
 * {@link AutopsyConfig#stagnationThresholdSeconds()} seconds, it is marked stagnant.
 */
public final class StagnationTracker {
    private static final long SNAPSHOT_INTERVAL_MS = 1000L;
    private static final long DIAGNOSED_SEVERITY_TTL_MS = 60_000L;

    private final Map<String, TrackedEntry> tracked = new HashMap<>();
    private final Map<String, DiagnosedSeverity> diagnosedSeverities = new HashMap<>();

    private long lastSnapshotMs = 0L;
    private int lastCpuSerial = Integer.MIN_VALUE;
    @Nullable
    private DiagnosedSeverity lastFullCpuSeverity;

    /**
     * Serializes an AE2 key using the shared client/server contract:
     * {@code aeKey.getType().getId() + "|" + aeKey.getId()}.
     */
    public static String serializeKey(@Nullable AEKey key) {
        if (key == null) {
            return "";
        }
        return key.getType().getId() + "|" + key.getId();
    }

    /**
     * Resets all snapshot timings and cached per-key severity hints.
     */
    public void reset() {
        tracked.clear();
        diagnosedSeverities.clear();
        lastSnapshotMs = 0L;
        lastFullCpuSeverity = null;
    }

    /**
     * Notifies the tracker that a full status packet arrived (e.g. initial open or CPU switch).
     */
    public void onFullStatusIncoming(int cpuSerial) {
        if (cpuSerial != lastCpuSerial) {
            lastCpuSerial = cpuSerial;
            reset();
        }
    }

    /**
     * Evaluates a 1-second snapshot against the latest merged {@link CraftingStatus}.
     */
    public void tick(@Nullable CraftingStatus status, int cpuSerial) {
        if (cpuSerial != lastCpuSerial) {
            lastCpuSerial = cpuSerial;
            reset();
        }

        if (status == null || status.getEntries().isEmpty()) {
            if (!tracked.isEmpty() || lastFullCpuSeverity != null) {
                reset();
            }
            return;
        }

        long nowMs = Util.getMillis();

        // While the player explicitly suspended the CPU, reset elapsed stagnation windows
        // so manually paused jobs do not falsely alarm.
        if (status.isSuspended()) {
            for (TrackedEntry entry : tracked.values()) {
                entry.unchangedSinceMs = nowMs;
            }
            lastSnapshotMs = nowMs;
            return;
        }

        if (lastSnapshotMs != 0L && (nowMs - lastSnapshotMs) < SNAPSHOT_INTERVAL_MS) {
            return;
        }
        lastSnapshotMs = nowMs;

        List<CraftingStatusEntry> entries = status.getEntries();
        Set<String> presentKeys = new HashSet<>(entries.size());

        for (CraftingStatusEntry entry : entries) {
            if (entry == null || entry.isDeleted()) {
                continue;
            }
            AEKey what = entry.getWhat();
            if (what == null) {
                continue;
            }
            long active = Math.max(0L, entry.getActiveAmount());
            long pending = Math.max(0L, entry.getPendingAmount());
            long remaining = active + pending;
            if (remaining <= 0L) {
                continue;
            }

            String keyId = serializeKey(what);
            presentKeys.add(keyId);

            TrackedEntry existing = tracked.get(keyId);
            if (existing == null) {
                tracked.put(keyId, new TrackedEntry(active, pending, remaining, nowMs));
            } else if (existing.remaining != remaining || existing.activeAmount != active) {
                existing.activeAmount = active;
                existing.pendingAmount = pending;
                existing.remaining = remaining;
                existing.unchangedSinceMs = nowMs;
            } else {
                existing.pendingAmount = pending;
            }
        }

        tracked.keySet().removeIf(k -> !presentKeys.contains(k));
        pruneExpiredSeverities(nowMs);
    }

    /**
     * Records diagnostic severity from a received {@link AutopsyReport} so stagnant slot pips
     * reflect real server-diagnosed severity (Red fault / Yellow blocked / Green working slow).
     */
    public void recordReport(@Nullable AutopsyReport report) {
        if (report == null) {
            return;
        }
        long nowMs = Util.getMillis();
        DiagnosedSeverity diagnosed = new DiagnosedSeverity(report.overallSeverity(), nowMs);
        if (!report.targetKeyId().isBlank()) {
            diagnosedSeverities.put(report.targetKeyId(), diagnosed);
        } else {
            lastFullCpuSeverity = diagnosed;
        }
    }

    /**
     * Returns stagnant status metadata if {@code entry} has stalled for at least the configured
     * threshold, or {@code null} if it is progressing normally.
     */
    @Nullable
    public StagnantInfo getStagnantInfo(@Nullable CraftingStatusEntry entry) {
        if (entry == null || entry.isDeleted() || entry.getWhat() == null) {
            return null;
        }
        long active = Math.max(0L, entry.getActiveAmount());
        long pending = Math.max(0L, entry.getPendingAmount());
        if (active + pending <= 0L) {
            return null;
        }

        String keyId = serializeKey(entry.getWhat());
        TrackedEntry state = tracked.get(keyId);
        if (state == null) {
            return null;
        }

        long nowMs = Util.getMillis();
        int stagnantSeconds = (int) Math.max(0L, (nowMs - state.unchangedSinceMs) / 1000L);
        int threshold = AutopsyConfig.stagnationThresholdSeconds();
        if (stagnantSeconds < threshold) {
            return null;
        }

        AutopsySeverity severity = resolveSeverity(keyId, active, nowMs);
        return new StagnantInfo(keyId, stagnantSeconds, severity);
    }

    public boolean isStagnant(@Nullable CraftingStatusEntry entry) {
        return getStagnantInfo(entry) != null;
    }

    private AutopsySeverity resolveSeverity(String keyId, long activeAmount, long nowMs) {
        DiagnosedSeverity perKey = diagnosedSeverities.get(keyId);
        if (perKey != null && (nowMs - perKey.recordedAtMs) <= DIAGNOSED_SEVERITY_TTL_MS) {
            return perKey.severity;
        }
        DiagnosedSeverity cpuFallback = lastFullCpuSeverity;
        if (cpuFallback != null
            && cpuFallback.severity == AutopsySeverity.OK
            && (nowMs - cpuFallback.recordedAtMs) <= DIAGNOSED_SEVERITY_TTL_MS) {
            return AutopsySeverity.OK;
        }
        // Before diagnosis: actively pushed/crafting entries default to ERROR (Red),
        // while purely scheduled/waiting entries default to WARNING (Yellow).
        return activeAmount > 0L ? AutopsySeverity.ERROR : AutopsySeverity.WARNING;
    }

    private void pruneExpiredSeverities(long nowMs) {
        diagnosedSeverities.values().removeIf(s -> (nowMs - s.recordedAtMs) > DIAGNOSED_SEVERITY_TTL_MS);
        if (lastFullCpuSeverity != null && (nowMs - lastFullCpuSeverity.recordedAtMs) > DIAGNOSED_SEVERITY_TTL_MS) {
            lastFullCpuSeverity = null;
        }
    }

    public record StagnantInfo(String keyId, int stagnantSeconds, AutopsySeverity severity) {
    }

    private static final class TrackedEntry {
        long activeAmount;
        long pendingAmount;
        long remaining;
        long unchangedSinceMs;

        TrackedEntry(long activeAmount, long pendingAmount, long remaining, long unchangedSinceMs) {
            this.activeAmount = activeAmount;
            this.pendingAmount = pendingAmount;
            this.remaining = remaining;
            this.unchangedSinceMs = unchangedSinceMs;
        }
    }

    private record DiagnosedSeverity(AutopsySeverity severity, long recordedAtMs) {
    }
}
