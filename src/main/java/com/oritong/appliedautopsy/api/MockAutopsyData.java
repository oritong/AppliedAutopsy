package com.oritong.appliedautopsy.api;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Generates realistic mock {@link AutopsyReport} payloads while
 * {@link AutopsyConfig#enableMockClientData()} is enabled for Wave 2 visual testing.
 */
public final class MockAutopsyData {
    private static final ResourceLocation OVERWORLD = ResourceLocation.fromNamespaceAndPath("minecraft", "overworld");
    private static final BlockPos DEFAULT_ORIGIN = new BlockPos(0, 64, 0);

    private MockAutopsyData() {
    }

    public static AutopsyReport buildReport(
        @Nullable String targetKeyId,
        @Nullable BlockPos anchorPos,
        @Nullable ResourceLocation dimensionId
    ) {
        String keyId = targetKeyId != null && !targetKeyId.isBlank()
            ? targetKeyId
            : "ae2:logic_processor";
        String displayName = deriveDisplayName(keyId);
        BlockPos origin = anchorPos != null ? anchorPos.immutable() : DEFAULT_ORIGIN;
        ResourceLocation dim = dimensionId != null ? dimensionId : OVERWORLD;

        List<ProviderTargetFinding> findings = List.of(
            new ProviderTargetFinding(
                AutopsyCause.NO_POWER,
                AutopsySeverity.ERROR,
                AutopsyPhase.RETURN_PENDING,
                dim,
                origin.offset(4, 1, -2),
                Direction.EAST,
                origin.offset(5, 1, -2),
                "ae2:inscriber",
                AutopsyCause.NO_POWER.titleKey(),
                List.of(),
                AutopsyCause.NO_POWER.detailKey(),
                List.of("0", "1600"),
                AutopsyCause.NO_POWER.defaultPriority()
            ),
            new ProviderTargetFinding(
                AutopsyCause.OUTPUT_FULL,
                AutopsySeverity.ERROR,
                AutopsyPhase.RETURN_PENDING,
                dim,
                origin.offset(4, 1, -1),
                Direction.EAST,
                origin.offset(5, 1, -1),
                "minecraft:blast_furnace",
                AutopsyCause.OUTPUT_FULL.titleKey(),
                List.of(),
                AutopsyCause.OUTPUT_FULL.detailKey(),
                List.of("64"),
                AutopsyCause.OUTPUT_FULL.defaultPriority()
            ),
            new ProviderTargetFinding(
                AutopsyCause.CHUNK_UNLOADED,
                AutopsySeverity.ERROR,
                AutopsyPhase.PUSH_FAILED,
                dim,
                origin.offset(180, 0, -96),
                Direction.SOUTH,
                origin.offset(180, 0, -95),
                "minecraft:furnace",
                AutopsyCause.CHUNK_UNLOADED.titleKey(),
                List.of(),
                AutopsyCause.CHUNK_UNLOADED.detailKey(),
                List.of("11", "-6"),
                AutopsyCause.CHUNK_UNLOADED.defaultPriority()
            ),
            new ProviderTargetFinding(
                AutopsyCause.BLOCKING_MODE_STALLED,
                AutopsySeverity.WARNING,
                AutopsyPhase.PUSH_FAILED,
                dim,
                origin.offset(-5, 0, 3),
                Direction.NORTH,
                origin.offset(-5, 0, 2),
                "minecraft:crafter",
                AutopsyCause.BLOCKING_MODE_STALLED.titleKey(),
                List.of(),
                AutopsyCause.BLOCKING_MODE_STALLED.detailKey(),
                List.of("minecraft:redstone"),
                AutopsyCause.BLOCKING_MODE_STALLED.defaultPriority()
            ),
            new ProviderTargetFinding(
                AutopsyCause.WORKING_SLOW,
                AutopsySeverity.OK,
                AutopsyPhase.HEALTHY,
                dim,
                origin.offset(-4, 0, 3),
                Direction.NORTH,
                origin.offset(-4, 0, 2),
                "minecraft:smoker",
                AutopsyCause.WORKING_SLOW.titleKey(),
                List.of(),
                AutopsyCause.WORKING_SLOW.detailKey(),
                List.of("12"),
                AutopsyCause.WORKING_SLOW.defaultPriority()
            )
        );

        ParallelSummary summary = new ParallelSummary(8, 3, 4, 1);
        return new AutopsyReport(
            keyId,
            displayName,
            128L,
            42L,
            System.currentTimeMillis(),
            AutopsySeverity.ERROR,
            summary,
            findings,
            false
        );
    }

    private static String deriveDisplayName(String keyId) {
        int colon = keyId.indexOf(':');
        String path = colon >= 0 ? keyId.substring(colon + 1) : keyId;
        String[] parts = path.split("[_/]");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) {
                sb.append(part.substring(1));
            }
        }
        return sb.isEmpty() ? keyId : sb.toString();
    }
}
