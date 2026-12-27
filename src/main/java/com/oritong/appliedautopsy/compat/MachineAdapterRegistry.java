package com.oritong.appliedautopsy.compat;

import com.oritong.appliedautopsy.AppliedAutopsy;
import com.oritong.appliedautopsy.api.AutopsyPhase;
import com.oritong.appliedautopsy.api.IMachineDiagnosticAdapter;
import com.oritong.appliedautopsy.api.ProviderTargetFinding;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Registry of optional, soft-dependency isolated {@link IMachineDiagnosticAdapter} instances.
 *
 * <p>Every adapter call is wrapped in {@code try/catch (Throwable)} so a mod compatibility
 * issue can never crash the diagnostic pipeline.
 */
public final class MachineAdapterRegistry {
    private static final List<IMachineDiagnosticAdapter> ADAPTERS = new CopyOnWriteArrayList<>();
    private static final Set<String> LOGGED_FAILURES = ConcurrentHashMap.newKeySet();

    static {
        register(new MekanismAdapter());
    }

    private MachineAdapterRegistry() {
    }

    public static void register(IMachineDiagnosticAdapter adapter) {
        Objects.requireNonNull(adapter, "adapter must not be null");
        String id = adapter.id();
        ADAPTERS.removeIf(existing -> existing.id().equals(id));
        ADAPTERS.add(adapter);
    }

    public static List<IMachineDiagnosticAdapter> adapters() {
        return List.copyOf(ADAPTERS);
    }

    public static Optional<ProviderTargetFinding> inspect(
        ServerLevel level,
        BlockPos providerPos,
        @Nullable Direction providerFace,
        BlockPos targetPos,
        @Nullable Direction targetSide,
        AutopsyPhase phase
    ) {
        if (level == null || providerPos == null || targetPos == null || !level.isLoaded(targetPos)) {
            return Optional.empty();
        }
        for (IMachineDiagnosticAdapter adapter : ADAPTERS) {
            boolean available;
            try {
                available = adapter.isAvailable();
            } catch (Throwable t) {
                logFailureOnce(adapter.id() + ":available", t);
                continue;
            }
            if (!available) {
                continue;
            }
            try {
                Optional<ProviderTargetFinding> result = adapter.inspect(
                    level, providerPos, providerFace, targetPos, targetSide, phase
                );
                if (result != null && result.isPresent()) {
                    return result;
                }
            } catch (Throwable t) {
                logFailureOnce(adapter.id() + ":inspect", t);
            }
        }
        return Optional.empty();
    }

    private static void logFailureOnce(String key, Throwable throwable) {
        if (LOGGED_FAILURES.add(key)) {
            AppliedAutopsy.LOGGER.warn("Machine diagnostic adapter '{}' failed; skipping safely", key, throwable);
        }
    }
}
