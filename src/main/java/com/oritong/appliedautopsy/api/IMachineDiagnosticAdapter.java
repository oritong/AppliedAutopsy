package com.oritong.appliedautopsy.api;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * Optional read-only adapter for inspecting mod-specific machines behind a pattern provider.
 * Implementations MUST never force-load chunks or mutate block entity state.
 */
public interface IMachineDiagnosticAdapter {
    String id();

    boolean isAvailable();

    Optional<ProviderTargetFinding> inspect(
        ServerLevel level,
        BlockPos providerPos,
        @Nullable Direction providerFace,
        BlockPos targetPos,
        @Nullable Direction targetSide,
        AutopsyPhase phase
    );
}
