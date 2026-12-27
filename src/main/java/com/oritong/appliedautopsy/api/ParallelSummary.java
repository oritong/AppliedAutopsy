package com.oritong.appliedautopsy.api;

import net.minecraft.network.FriendlyByteBuf;

/**
 * Aggregated health counts across parallel pattern providers serving the same stalled recipe.
 */
public record ParallelSummary(
    int totalProviders,
    int normalCount,
    int anomalyCount,
    int unloadedCount
) {
    public static final ParallelSummary EMPTY = new ParallelSummary(0, 0, 0, 0);

    public ParallelSummary {
        totalProviders = Math.max(0, totalProviders);
        normalCount = Math.max(0, normalCount);
        anomalyCount = Math.max(0, anomalyCount);
        unloadedCount = Math.max(0, unloadedCount);
    }

    public boolean hasAnomalies() {
        return anomalyCount > 0 || unloadedCount > 0;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(totalProviders);
        buf.writeVarInt(normalCount);
        buf.writeVarInt(anomalyCount);
        buf.writeVarInt(unloadedCount);
    }

    public static ParallelSummary decode(FriendlyByteBuf buf) {
        return new ParallelSummary(
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt()
        );
    }
}
