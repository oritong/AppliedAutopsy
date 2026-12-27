package com.oritong.appliedautopsy.api;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Single diagnostic finding tied to a pattern provider (block or cable part) and
 * optionally a target machine block facing it.
 */
public record ProviderTargetFinding(
    AutopsyCause cause,
    AutopsySeverity severity,
    AutopsyPhase phase,
    ResourceLocation dimensionId,
    BlockPos providerPos,
    @Nullable Direction providerFace,
    @Nullable BlockPos targetPos,
    String targetBlockName,
    String titleKey,
    List<String> titleArgs,
    String detailKey,
    List<String> detailArgs,
    int priority
) {
    private static final int MAX_STRING_LEN = 512;
    private static final int MAX_ARGS = 16;

    public ProviderTargetFinding {
        Objects.requireNonNull(cause, "cause must not be null");
        severity = severity != null ? severity : cause.severity();
        phase = phase != null ? phase : cause.defaultPhase();
        Objects.requireNonNull(dimensionId, "dimensionId must not be null");
        providerPos = Objects.requireNonNull(providerPos, "providerPos must not be null").immutable();
        targetPos = targetPos != null ? targetPos.immutable() : null;
        targetBlockName = targetBlockName != null ? targetBlockName : "";
        titleKey = titleKey != null && !titleKey.isBlank() ? titleKey : cause.titleKey();
        titleArgs = titleArgs != null ? List.copyOf(titleArgs) : List.of();
        detailKey = detailKey != null && !detailKey.isBlank() ? detailKey : cause.detailKey();
        detailArgs = detailArgs != null ? List.copyOf(detailArgs) : List.of();
    }

    public AutopsyIconSpec icon() {
        return cause.icon();
    }

    public BlockPos primaryLocatePos() {
        return targetPos != null ? targetPos : providerPos;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(cause.ordinal());
        buf.writeVarInt(severity.ordinal());
        buf.writeVarInt(phase.ordinal());
        buf.writeResourceLocation(dimensionId);
        buf.writeBlockPos(providerPos);

        buf.writeBoolean(providerFace != null);
        if (providerFace != null) {
            buf.writeVarInt(providerFace.get3DDataValue());
        }

        buf.writeBoolean(targetPos != null);
        if (targetPos != null) {
            buf.writeBlockPos(targetPos);
        }

        buf.writeUtf(targetBlockName, MAX_STRING_LEN);
        buf.writeUtf(titleKey, MAX_STRING_LEN);
        writeStringList(buf, titleArgs);
        buf.writeUtf(detailKey, MAX_STRING_LEN);
        writeStringList(buf, detailArgs);
        buf.writeVarInt(priority);
    }

    public static ProviderTargetFinding decode(FriendlyByteBuf buf) {
        AutopsyCause cause = AutopsyCause.byOrdinalSafe(buf.readVarInt());
        AutopsySeverity severity = AutopsySeverity.byOrdinalSafe(buf.readVarInt());
        AutopsyPhase phase = AutopsyPhase.byOrdinalSafe(buf.readVarInt());
        ResourceLocation dimensionId = buf.readResourceLocation();
        BlockPos providerPos = buf.readBlockPos();

        Direction providerFace = buf.readBoolean() ? Direction.from3DDataValue(buf.readVarInt()) : null;
        BlockPos targetPos = buf.readBoolean() ? buf.readBlockPos() : null;

        String targetBlockName = buf.readUtf(MAX_STRING_LEN);
        String titleKey = buf.readUtf(MAX_STRING_LEN);
        List<String> titleArgs = readStringList(buf);
        String detailKey = buf.readUtf(MAX_STRING_LEN);
        List<String> detailArgs = readStringList(buf);
        int priority = buf.readVarInt();

        return new ProviderTargetFinding(
            cause,
            severity,
            phase,
            dimensionId,
            providerPos,
            providerFace,
            targetPos,
            targetBlockName,
            titleKey,
            titleArgs,
            detailKey,
            detailArgs,
            priority
        );
    }

    private static void writeStringList(FriendlyByteBuf buf, List<String> list) {
        int count = Math.min(list.size(), MAX_ARGS);
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            String value = list.get(i);
            buf.writeUtf(value != null ? value : "", MAX_STRING_LEN);
        }
    }

    private static List<String> readStringList(FriendlyByteBuf buf) {
        int count = Math.max(0, Math.min(buf.readVarInt(), MAX_ARGS));
        if (count == 0) {
            return List.of();
        }
        List<String> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            result.add(buf.readUtf(MAX_STRING_LEN));
        }
        return result;
    }
}
