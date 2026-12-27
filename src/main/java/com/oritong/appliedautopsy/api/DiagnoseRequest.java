package com.oritong.appliedautopsy.api;

import net.minecraft.network.FriendlyByteBuf;

/**
 * Client-to-server request to inspect the player's currently open {@code CraftingCPUMenu}.
 * An empty {@code targetKeyId} requests a scan of the full active crafting job.
 */
public record DiagnoseRequest(
    int containerId,
    String targetKeyId,
    boolean forceRefresh
) {
    private static final int MAX_KEY_ID_LEN = 512;

    public DiagnoseRequest {
        targetKeyId = targetKeyId != null ? targetKeyId : "";
    }

    public boolean targetsSpecificKey() {
        return !targetKeyId.isBlank();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(containerId);
        buf.writeUtf(targetKeyId, MAX_KEY_ID_LEN);
        buf.writeBoolean(forceRefresh);
    }

    public static DiagnoseRequest decode(FriendlyByteBuf buf) {
        int containerId = buf.readVarInt();
        String targetKeyId = buf.readUtf(MAX_KEY_ID_LEN);
        boolean forceRefresh = buf.readBoolean();
        return new DiagnoseRequest(containerId, targetKeyId, forceRefresh);
    }
}
