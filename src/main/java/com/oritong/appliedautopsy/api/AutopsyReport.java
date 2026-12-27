package com.oritong.appliedautopsy.api;

import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Complete read-only diagnostic report returned for a crafting CPU or a specific stalled key.
 */
public record AutopsyReport(
    String targetKeyId,
    String targetDisplayName,
    long requestedAmount,
    long craftedAmount,
    long timestampMs,
    AutopsySeverity overallSeverity,
    ParallelSummary summary,
    List<ProviderTargetFinding> findings,
    boolean fromCache
) {
    private static final int MAX_STRING_LEN = 512;
    private static final int MAX_FINDINGS = 256;

    public AutopsyReport {
        targetKeyId = targetKeyId != null ? targetKeyId : "";
        targetDisplayName = targetDisplayName != null ? targetDisplayName : "";
        requestedAmount = Math.max(0L, requestedAmount);
        craftedAmount = Math.max(0L, craftedAmount);
        overallSeverity = overallSeverity != null ? overallSeverity : AutopsySeverity.OK;
        summary = summary != null ? summary : ParallelSummary.EMPTY;
        findings = findings != null ? List.copyOf(findings) : List.of();
    }

    public boolean isEmpty() {
        return findings.isEmpty();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(targetKeyId, MAX_STRING_LEN);
        buf.writeUtf(targetDisplayName, MAX_STRING_LEN);
        buf.writeVarLong(requestedAmount);
        buf.writeVarLong(craftedAmount);
        buf.writeLong(timestampMs);
        buf.writeVarInt(overallSeverity.ordinal());
        summary.encode(buf);

        int count = Math.min(findings.size(), MAX_FINDINGS);
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            Objects.requireNonNull(findings.get(i), "finding must not be null").encode(buf);
        }
        buf.writeBoolean(fromCache);
    }

    public static AutopsyReport decode(FriendlyByteBuf buf) {
        String targetKeyId = buf.readUtf(MAX_STRING_LEN);
        String targetDisplayName = buf.readUtf(MAX_STRING_LEN);
        long requestedAmount = buf.readVarLong();
        long craftedAmount = buf.readVarLong();
        long timestampMs = buf.readLong();
        AutopsySeverity overallSeverity = AutopsySeverity.byOrdinalSafe(buf.readVarInt());
        ParallelSummary summary = ParallelSummary.decode(buf);

        int count = Math.max(0, Math.min(buf.readVarInt(), MAX_FINDINGS));
        List<ProviderTargetFinding> findings = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            findings.add(ProviderTargetFinding.decode(buf));
        }
        boolean fromCache = buf.readBoolean();

        return new AutopsyReport(
            targetKeyId,
            targetDisplayName,
            requestedAmount,
            craftedAmount,
            timestampMs,
            overallSeverity,
            summary,
            findings,
            fromCache
        );
    }

    public static AutopsyReport empty(String targetKeyId, String targetDisplayName) {
        return new AutopsyReport(
            targetKeyId,
            targetDisplayName,
            0L,
            0L,
            System.currentTimeMillis(),
            AutopsySeverity.OK,
            ParallelSummary.EMPTY,
            List.of(),
            false
        );
    }

    public AutopsyReport withFromCache(boolean cached) {
        return new AutopsyReport(
            targetKeyId,
            targetDisplayName,
            requestedAmount,
            craftedAmount,
            timestampMs,
            overallSeverity,
            summary,
            findings,
            cached
        );
    }
}
