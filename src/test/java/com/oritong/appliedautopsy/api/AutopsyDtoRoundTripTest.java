package com.oritong.appliedautopsy.api;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutopsyDtoRoundTripTest {
    private static final ResourceLocation OVERWORLD = ResourceLocation.fromNamespaceAndPath("minecraft", "overworld");
    private static final ResourceLocation NETHER = ResourceLocation.fromNamespaceAndPath("minecraft", "the_nether");

    @Test
    void diagnoseRequestRoundTrip() {
        DiagnoseRequest original = new DiagnoseRequest(42, "ae2:i|minecraft:iron_ingot", true);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        original.encode(buf);

        DiagnoseRequest decoded = DiagnoseRequest.decode(buf);
        assertEquals(original, decoded);
        assertEquals(0, buf.readableBytes());
        assertTrue(decoded.targetsSpecificKey());

        DiagnoseRequest fullJob = new DiagnoseRequest(7, null, false);
        assertEquals("", fullJob.targetKeyId());
        assertFalse(fullJob.targetsSpecificKey());
        fullJob.encode(buf);
        assertEquals(fullJob, DiagnoseRequest.decode(buf));
        assertEquals(0, buf.readableBytes());
    }

    @Test
    void parallelSummaryRoundTrip() {
        ParallelSummary original = new ParallelSummary(12, 7, 3, 2);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        original.encode(buf);

        ParallelSummary decoded = ParallelSummary.decode(buf);
        assertEquals(original, decoded);
        assertTrue(decoded.hasAnomalies());
        assertEquals(0, buf.readableBytes());

        ParallelSummary healthy = new ParallelSummary(4, 4, 0, 0);
        assertFalse(healthy.hasAnomalies());
        healthy.encode(buf);
        assertEquals(healthy, ParallelSummary.decode(buf));
    }

    @Test
    void providerTargetFindingRoundTripWithAndWithoutNullables() {
        ProviderTargetFinding full = new ProviderTargetFinding(
            AutopsyCause.NO_POWER,
            AutopsySeverity.ERROR,
            AutopsyPhase.RETURN_PENDING,
            OVERWORLD,
            new BlockPos(10, 64, -20),
            Direction.EAST,
            new BlockPos(11, 64, -20),
            "ae2:inscriber",
            AutopsyCause.NO_POWER.titleKey(),
            List.of("inscriber"),
            AutopsyCause.NO_POWER.detailKey(),
            List.of("0", "1600"),
            AutopsyCause.NO_POWER.defaultPriority()
        );

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        full.encode(buf);
        ProviderTargetFinding decodedFull = ProviderTargetFinding.decode(buf);
        assertEquals(full, decodedFull);
        assertEquals(new BlockPos(11, 64, -20), decodedFull.primaryLocatePos());
        assertEquals(0, buf.readableBytes());

        ProviderTargetFinding minimal = new ProviderTargetFinding(
            AutopsyCause.REDSTONE_LOCKED,
            AutopsySeverity.WARNING,
            AutopsyPhase.PUSH_FAILED,
            NETHER,
            new BlockPos(-100, 70, 55),
            null,
            null,
            "ae2:pattern_provider",
            AutopsyCause.REDSTONE_LOCKED.titleKey(),
            List.of(),
            AutopsyCause.REDSTONE_LOCKED.detailKey(),
            List.of("LOCK_WHILE_HIGH"),
            AutopsyCause.REDSTONE_LOCKED.defaultPriority()
        );

        minimal.encode(buf);
        ProviderTargetFinding decodedMinimal = ProviderTargetFinding.decode(buf);
        assertEquals(minimal, decodedMinimal);
        assertNull(decodedMinimal.providerFace());
        assertNull(decodedMinimal.targetPos());
        assertEquals(new BlockPos(-100, 70, 55), decodedMinimal.primaryLocatePos());
        assertEquals(0, buf.readableBytes());
    }

    @Test
    void autopsyReportRoundTripPreservesFindingsAndFlags() {
        BlockPos origin = new BlockPos(5, 65, -8);
        List<ProviderTargetFinding> findings = List.of(
            new ProviderTargetFinding(
                AutopsyCause.NO_POWER,
                AutopsySeverity.ERROR,
                AutopsyPhase.RETURN_PENDING,
                OVERWORLD,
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
                OVERWORLD,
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
                OVERWORLD,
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
                OVERWORLD,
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
                OVERWORLD,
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
        AutopsyReport original = new AutopsyReport(
            "ae2:logic_processor",
            "Logic Processor",
            128L,
            42L,
            1_700_000_000_000L,
            AutopsySeverity.ERROR,
            new ParallelSummary(8, 3, 4, 1),
            findings,
            true
        );

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        original.encode(buf);

        AutopsyReport decoded = AutopsyReport.decode(buf);
        assertEquals(original, decoded);
        assertTrue(decoded.fromCache());
        assertEquals(5, decoded.findings().size());
        assertEquals(0, buf.readableBytes());
    }
}
