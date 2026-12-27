package com.oritong.appliedautopsy.server;

import appeng.api.config.LockCraftingMode;
import appeng.api.config.Settings;
import appeng.api.config.YesNo;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.CraftingJobStatus;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.util.IConfigManager;
import appeng.crafting.execution.ExecutingCraftingJob;
import appeng.crafting.inv.ListCraftingInventory;
import appeng.helpers.patternprovider.PatternProviderLogic;
import appeng.helpers.patternprovider.PatternProviderLogicHost;
import appeng.helpers.patternprovider.PatternProviderReturnInventory;
import appeng.helpers.patternprovider.UnlockCraftingEvent;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import appeng.me.service.CraftingService;
import appeng.menu.me.crafting.CraftingCPUMenu;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import com.oritong.appliedautopsy.api.AutopsyBridges;
import com.oritong.appliedautopsy.api.AutopsyCause;
import com.oritong.appliedautopsy.api.AutopsyConfig;
import com.oritong.appliedautopsy.api.AutopsyPhase;
import com.oritong.appliedautopsy.api.AutopsyReport;
import com.oritong.appliedautopsy.api.AutopsySeverity;
import com.oritong.appliedautopsy.api.DiagnoseRequest;
import com.oritong.appliedautopsy.api.IServerDiagnoser;
import com.oritong.appliedautopsy.api.ParallelSummary;
import com.oritong.appliedautopsy.api.ProviderTargetFinding;
import com.oritong.appliedautopsy.compat.MachineAdapterRegistry;
import com.oritong.appliedautopsy.mixin.accessor.CraftingCPUMenuAccessor;
import com.oritong.appliedautopsy.mixin.accessor.CraftingCpuLogicAccessor;
import com.oritong.appliedautopsy.mixin.accessor.ExecutingCraftingJobAccessor;
import com.oritong.appliedautopsy.mixin.accessor.PatternProviderLogicAccessor;
import com.oritong.appliedautopsy.mixin.accessor.TaskProgressAccessor;
import com.oritong.appliedautopsy.platform.CapabilityBridge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Strictly on-demand, read-only server diagnostic engine for AE2 crafting CPUs.
 *
 * <p>Performs ZERO passive ServerTick polling, validates container ownership and CPU membership,
 * respects a bounded TTL cache ({@link AutopsyConfig#serverCacheSeconds()}), never force-loads
 * chunks, and never mutates AE2 or machine block entity state.
 */
public final class ServerAutopsyService implements IServerDiagnoser {
    private static final int MAX_EVALUATED_PROVIDERS = 128;

    private final DiagnosticCache cache = new DiagnosticCache();

    public static void register() {
        AutopsyBridges.setServerDiagnoser(new ServerAutopsyService());
    }

    public void clearCache() {
        cache.clear();
    }

    @Override
    public AutopsyReport diagnose(ServerPlayer player, DiagnoseRequest request) {
        if (player == null || request == null) {
            return AutopsyReport.empty("", "");
        }

        String normalizedTarget = KeyMatcher.normalize(request.targetKeyId());

        // Security & ownership verification
        if (!(player.containerMenu instanceof CraftingCPUMenu cpuMenu)) {
            return AutopsyReport.empty(normalizedTarget, normalizedTarget);
        }
        if (request.containerId() > 0 && cpuMenu.containerId != request.containerId()) {
            return AutopsyReport.empty(normalizedTarget, normalizedTarget);
        }

        CraftingCPUMenuAccessor menuAcc = (CraftingCPUMenuAccessor) (Object) cpuMenu;
        CraftingCPUCluster cpu = menuAcc.getCpu();
        IGrid grid = menuAcc.getGridField();
        if (cpu == null || cpu.isDestroyed() || grid == null) {
            return AutopsyReport.empty(normalizedTarget, normalizedTarget);
        }
        if (!(grid.getCraftingService() instanceof CraftingService craftingService) || !craftingService.hasCpu(cpu)) {
            return AutopsyReport.empty(normalizedTarget, normalizedTarget);
        }
        if (cpu.craftingLogic == null || !cpu.craftingLogic.hasJob()) {
            return AutopsyReport.empty(normalizedTarget, normalizedTarget);
        }

        CraftingCpuLogicAccessor cpuLogicAcc = (CraftingCpuLogicAccessor) (Object) cpu.craftingLogic;
        ExecutingCraftingJob job = cpuLogicAcc.getJob();
        if (job == null) {
            return AutopsyReport.empty(normalizedTarget, normalizedTarget);
        }

        // Cache lookup (bypassed on forceRefresh)
        ResourceLocation cpuDim = resolveCpuDimension(cpu, player);
        DiagnosticCache.CacheKey cacheKey = DiagnosticCache.keyOf(
            cpuDim,
            cpu.getBoundsMin(),
            cpu.getBoundsMax(),
            System.identityHashCode(cpu),
            normalizedTarget
        );
        int cacheSeconds = AutopsyConfig.serverCacheSeconds();
        long nowMs = System.currentTimeMillis();
        if (!request.forceRefresh() && cacheSeconds > 0) {
            AutopsyReport cached = cache.getIfValid(cacheKey, nowMs);
            if (cached != null) {
                return cached;
            }
        }

        // Run strictly read-only two-phase diagnosis
        AutopsyReport report = runDiagnosis(
            cpu,
            cpuLogicAcc,
            job,
            craftingService,
            normalizedTarget,
            nowMs
        );

        if (cacheSeconds > 0) {
            cache.put(cacheKey, report, cacheSeconds, nowMs);
        }
        return report;
    }

    private AutopsyReport runDiagnosis(
        CraftingCPUCluster cpu,
        CraftingCpuLogicAccessor cpuLogicAcc,
        ExecutingCraftingJob job,
        CraftingService craftingService,
        String normalizedTarget,
        long nowMs
    ) {
        ExecutingCraftingJobAccessor jobAcc = (ExecutingCraftingJobAccessor) (Object) job;
        boolean cantStoreItems = cpuLogicAcc.getCantStoreItems();

        List<IPatternDetails> pendingTaskPatterns = new ArrayList<>();
        Map<IPatternDetails, ?> tasks = jobAcc.getTasks();
        if (tasks != null) {
            for (Map.Entry<IPatternDetails, ?> entry : tasks.entrySet()) {
                IPatternDetails pattern = entry.getKey();
                Object progressObj = entry.getValue();
                if (pattern == null || !(progressObj instanceof TaskProgressAccessor progress)) {
                    continue;
                }
                if (progress.getValue() > 0L && KeyMatcher.patternMatches(pattern, normalizedTarget)) {
                    pendingTaskPatterns.add(pattern);
                }
            }
        }

        List<AEKey> matchingWaitingKeys = new ArrayList<>();
        long matchingWaitingAmount = 0L;
        ListCraftingInventory waitingForInv = jobAcc.getWaitingFor();
        if (waitingForInv != null && waitingForInv.list != null) {
            for (Object2LongMap.Entry<AEKey> entry : waitingForInv.list) {
                long amount = entry.getLongValue();
                AEKey key = entry.getKey();
                if (amount > 0L && key != null && KeyMatcher.matches(key, normalizedTarget)) {
                    matchingWaitingKeys.add(key);
                    matchingWaitingAmount += amount;
                }
            }
        }

        // Compute display name and progress counters
        ProgressInfo progressInfo = computeProgress(
            cpu, jobAcc, normalizedTarget, matchingWaitingKeys, matchingWaitingAmount, pendingTaskPatterns
        );

        List<ProviderTargetFinding> findings = new ArrayList<>();
        Set<FindingKey> seenFindings = new HashSet<>();

        // Phase A: Push failed (pending patterns unable to push)
        Set<PatternProviderLogic> phaseAVisited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (IPatternDetails pattern : pendingTaskPatterns) {
            if (phaseAVisited.size() >= MAX_EVALUATED_PROVIDERS) {
                break;
            }
            Iterable<ICraftingProvider> providers = craftingService.getProviders(pattern);
            if (providers == null) {
                continue;
            }
            for (ICraftingProvider provider : providers) {
                if (!(provider instanceof PatternProviderLogic logic)) {
                    continue;
                }
                if (!phaseAVisited.add(logic)) {
                    continue;
                }
                if (phaseAVisited.size() > MAX_EVALUATED_PROVIDERS) {
                    break;
                }
                diagnosePhaseA(logic, findings, seenFindings);
            }
        }

        // Phase B: Pushed, awaiting return (all providers holding matching patterns)
        Set<PatternProviderLogic> phaseBProviders = Collections.newSetFromMap(new IdentityHashMap<>());
        for (AEKey waitingKey : matchingWaitingKeys) {
            if (phaseBProviders.size() >= MAX_EVALUATED_PROVIDERS) {
                break;
            }
            for (IPatternDetails pattern : craftingService.getCraftingFor(waitingKey)) {
                collectPatternProviders(craftingService, pattern, phaseBProviders);
                if (phaseBProviders.size() >= MAX_EVALUATED_PROVIDERS) {
                    break;
                }
            }
        }
        for (IPatternDetails pattern : pendingTaskPatterns) {
            if (phaseBProviders.size() >= MAX_EVALUATED_PROVIDERS) {
                break;
            }
            collectPatternProviders(craftingService, pattern, phaseBProviders);
        }

        int normalCount = 0;
        int anomalyCount = 0;
        int unloadedCount = 0;
        List<HealthyTarget> healthyTargets = new ArrayList<>();

        for (PatternProviderLogic logic : phaseBProviders) {
            ProviderPhaseBOutcome outcome = diagnosePhaseB(
                logic, cantStoreItems, findings, seenFindings, healthyTargets
            );
            switch (outcome) {
                case ANOMALY -> anomalyCount++;
                case UNLOADED -> unloadedCount++;
                case NORMAL -> normalCount++;
            }
        }

        int totalProviders = normalCount + anomalyCount + unloadedCount;

        // If ALL evaluated providers for the target are normal and no Phase A push issue exists, emit WORKING_SLOW
        if (totalProviders > 0 && anomalyCount == 0 && unloadedCount == 0 && normalCount > 0 && findings.isEmpty()) {
            for (HealthyTarget healthy : healthyTargets) {
                addFinding(
                    findings,
                    seenFindings,
                    new ProviderTargetFinding(
                        AutopsyCause.WORKING_SLOW,
                        AutopsySeverity.OK,
                        AutopsyPhase.HEALTHY,
                        healthy.dimensionId(),
                        healthy.providerPos(),
                        healthy.providerFace(),
                        healthy.targetPos(),
                        healthy.targetBlockName(),
                        AutopsyCause.WORKING_SLOW.titleKey(),
                        List.of(),
                        AutopsyCause.WORKING_SLOW.detailKey(),
                        List.of(String.valueOf(totalProviders)),
                        AutopsyCause.WORKING_SLOW.defaultPriority()
                    )
                );
            }
        }

        // Sort highest urgency first (matching AutopsyCause.defaultPriority() where 100 = most severe, 10 = OK)
        findings.sort(
            Comparator.comparingInt(ProviderTargetFinding::priority).reversed()
                .thenComparing(Comparator.comparingInt((ProviderTargetFinding f) -> f.severity().priorityRank()).reversed())
        );

        AutopsySeverity overallSeverity = AutopsySeverity.OK;
        for (ProviderTargetFinding finding : findings) {
            overallSeverity = AutopsySeverity.worst(overallSeverity, finding.severity());
        }

        ParallelSummary summary = new ParallelSummary(totalProviders, normalCount, anomalyCount, unloadedCount);

        return new AutopsyReport(
            progressInfo.targetKeyId(),
            progressInfo.displayName(),
            progressInfo.requestedAmount(),
            progressInfo.craftedAmount(),
            nowMs,
            overallSeverity,
            summary,
            findings,
            false
        );
    }

    private void diagnosePhaseA(
        PatternProviderLogic logic,
        List<ProviderTargetFinding> findings,
        Set<FindingKey> seenFindings
    ) {
        PatternProviderLogicAccessor acc = (PatternProviderLogicAccessor) (Object) logic;
        PatternProviderLogicHost host = acc.getHost();
        BlockEntity providerBe = host != null ? host.getBlockEntity() : null;
        if (providerBe == null || !(providerBe.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos providerPos = providerBe.getBlockPos().immutable();
        ResourceLocation dim = level.dimension().location();

        if (!level.isLoaded(providerPos)) {
            addChunkUnloadedFinding(findings, seenFindings, dim, providerPos, null, providerPos, AutopsyPhase.PUSH_FAILED);
            return;
        }

        // 1. Read-only redstone / crafting lock check (never calls mutating getCraftingLockedReason())
        LockCraftingMode lockReason = readCraftingLockedReasonReadOnly(acc, level, providerPos);
        if (lockReason != LockCraftingMode.NONE) {
            addFinding(
                findings,
                seenFindings,
                new ProviderTargetFinding(
                    AutopsyCause.REDSTONE_LOCKED,
                    AutopsySeverity.WARNING,
                    AutopsyPhase.PUSH_FAILED,
                    dim,
                    providerPos,
                    acc.getSendDirection(),
                    null,
                    resolveBlockId(level, providerPos),
                    AutopsyCause.REDSTONE_LOCKED.titleKey(),
                    List.of(),
                    AutopsyCause.REDSTONE_LOCKED.detailKey(),
                    List.of(lockReason.name()),
                    AutopsyCause.REDSTONE_LOCKED.defaultPriority()
                )
            );
        }

        // 2. Internal sendList backlog
        List<GenericStack> sendList = acc.getSendList();
        if (sendList != null && !sendList.isEmpty()) {
            addFinding(
                findings,
                seenFindings,
                new ProviderTargetFinding(
                    AutopsyCause.SEND_LIST_BACKLOG,
                    AutopsySeverity.WARNING,
                    AutopsyPhase.PUSH_FAILED,
                    dim,
                    providerPos,
                    acc.getSendDirection(),
                    null,
                    resolveBlockId(level, providerPos),
                    AutopsyCause.SEND_LIST_BACKLOG.titleKey(),
                    List.of(),
                    AutopsyCause.SEND_LIST_BACKLOG.detailKey(),
                    List.of(String.valueOf(sendList.size())),
                    AutopsyCause.SEND_LIST_BACKLOG.defaultPriority()
                )
            );
        }

        // 3. Blocking mode residue on active target faces
        if (logic.isBlocking()) {
            Set<Direction> activeSides = resolveActiveSides(host, acc);
            for (Direction face : activeSides) {
                BlockPos targetPos = providerPos.relative(face);
                if (!level.isLoaded(targetPos)) {
                    addChunkUnloadedFinding(findings, seenFindings, dim, providerPos, face, targetPos, AutopsyPhase.PUSH_FAILED);
                    continue;
                }
                Direction accessSide = face.getOpposite();
                CapabilityBridge.InventoryProbe inv = CapabilityBridge.probeInventory(level, targetPos, accessSide);
                CapabilityBridge.FluidProbe fluid = CapabilityBridge.probeFluid(level, targetPos, accessSide);
                boolean hasItemResidue = inv.present() && !inv.isEmpty();
                boolean hasFluidResidue = fluid.present() && !fluid.isEmpty();
                if (hasItemResidue || hasFluidResidue) {
                    String detail = hasItemResidue
                        ? inv.totalItems() + " items"
                        : fluid.totalFluidMb() + " mB";
                    addFinding(
                        findings,
                        seenFindings,
                        new ProviderTargetFinding(
                            AutopsyCause.BLOCKING_MODE_STALLED,
                            AutopsySeverity.WARNING,
                            AutopsyPhase.PUSH_FAILED,
                            dim,
                            providerPos,
                            face,
                            targetPos,
                            resolveBlockId(level, targetPos),
                            AutopsyCause.BLOCKING_MODE_STALLED.titleKey(),
                            List.of(),
                            AutopsyCause.BLOCKING_MODE_STALLED.detailKey(),
                            List.of(detail),
                            AutopsyCause.BLOCKING_MODE_STALLED.defaultPriority()
                        )
                    );
                }
            }
        }
    }

    private ProviderPhaseBOutcome diagnosePhaseB(
        PatternProviderLogic logic,
        boolean cpuCantStoreItems,
        List<ProviderTargetFinding> findings,
        Set<FindingKey> seenFindings,
        List<HealthyTarget> healthyTargets
    ) {
        PatternProviderLogicAccessor acc = (PatternProviderLogicAccessor) (Object) logic;
        PatternProviderLogicHost host = acc.getHost();
        BlockEntity providerBe = host != null ? host.getBlockEntity() : null;
        if (providerBe == null || !(providerBe.getLevel() instanceof ServerLevel level)) {
            return ProviderPhaseBOutcome.ANOMALY;
        }
        BlockPos providerPos = providerBe.getBlockPos().immutable();
        ResourceLocation dim = level.dimension().location();

        if (!level.isLoaded(providerPos)) {
            addChunkUnloadedFinding(findings, seenFindings, dim, providerPos, null, providerPos, AutopsyPhase.PUSH_FAILED);
            return ProviderPhaseBOutcome.UNLOADED;
        }

        Set<Direction> activeSides = resolveActiveSides(host, acc);
        if (activeSides.isEmpty()) {
            addFinding(
                findings,
                seenFindings,
                new ProviderTargetFinding(
                    AutopsyCause.MISSING_TARGET,
                    AutopsySeverity.ERROR,
                    AutopsyPhase.PUSH_FAILED,
                    dim,
                    providerPos,
                    null,
                    null,
                    resolveBlockId(level, providerPos),
                    AutopsyCause.MISSING_TARGET.titleKey(),
                    List.of(),
                    AutopsyCause.MISSING_TARGET.detailKey(),
                    List.of("no_active_side"),
                    AutopsyCause.MISSING_TARGET.defaultPriority()
                )
            );
            return ProviderPhaseBOutcome.ANOMALY;
        }

        boolean returnBlocked = cpuCantStoreItems || hasReturnInvBacklog(acc);
        boolean sawAnomaly = false;
        boolean sawUnloaded = false;
        boolean sawNormal = false;

        for (Direction face : activeSides) {
            BlockPos targetPos = providerPos.relative(face);
            Direction accessSide = face.getOpposite();

            // P0: Unloaded chunk or missing/air target block (NEVER force-load!)
            if (!level.isLoaded(targetPos)) {
                addChunkUnloadedFinding(findings, seenFindings, dim, providerPos, face, targetPos, AutopsyPhase.PUSH_FAILED);
                sawUnloaded = true;
                continue;
            }

            BlockState targetState = level.getBlockState(targetPos);
            BlockEntity targetBe = level.getBlockEntity(targetPos);
            if (targetState.isAir() || (targetBe == null && !CapabilityBridge.hasAnyTargetCapability(level, targetPos, accessSide))) {
                addFinding(
                    findings,
                    seenFindings,
                    new ProviderTargetFinding(
                        AutopsyCause.MISSING_TARGET,
                        AutopsySeverity.ERROR,
                        AutopsyPhase.PUSH_FAILED,
                        dim,
                        providerPos,
                        face,
                        targetPos,
                        resolveBlockId(level, targetPos),
                        AutopsyCause.MISSING_TARGET.titleKey(),
                        List.of(),
                        AutopsyCause.MISSING_TARGET.detailKey(),
                        List.of(face.getName()),
                        AutopsyCause.MISSING_TARGET.defaultPriority()
                    )
                );
                sawAnomaly = true;
                continue;
            }

            String targetBlockName = resolveBlockId(level, targetPos);

            // P1: Passive buffer 1-hop stagnation check (NO recursion down pipes/cables!)
            if (CapabilityBridge.isPassiveStorageCandidate(level, targetPos, accessSide)) {
                CapabilityBridge.InventoryProbe inv = CapabilityBridge.probeInventory(level, targetPos, accessSide);
                if (!inv.isEmpty()) {
                    addFinding(
                        findings,
                        seenFindings,
                        new ProviderTargetFinding(
                            AutopsyCause.PASSIVE_BUFFER_STALLED,
                            AutopsySeverity.WARNING,
                            AutopsyPhase.RETURN_PENDING,
                            dim,
                            providerPos,
                            face,
                            targetPos,
                            targetBlockName,
                            AutopsyCause.PASSIVE_BUFFER_STALLED.titleKey(),
                            List.of(),
                            AutopsyCause.PASSIVE_BUFFER_STALLED.detailKey(),
                            List.of(String.valueOf(inv.totalItems())),
                            AutopsyCause.PASSIVE_BUFFER_STALLED.defaultPriority()
                        )
                    );
                    sawAnomaly = true;
                    continue;
                }
            }

            // P2: Soft-dependency isolated mod adapters (e.g., MekanismAdapter)
            Optional<ProviderTargetFinding> adapterFinding = MachineAdapterRegistry.inspect(
                level, providerPos, face, targetPos, accessSide, AutopsyPhase.RETURN_PENDING
            );
            if (adapterFinding.isPresent()) {
                addFinding(findings, seenFindings, adapterFinding.get());
                sawAnomaly = true;
                continue;
            }

            // P3: Pure CapabilityBridge fallback checks
            CapabilityBridge.EnergyProbe energy = CapabilityBridge.probeEnergy(level, targetPos, accessSide);
            if (energy.present() && energy.isEmpty() && energy.maxStored() > 0) {
                addFinding(
                    findings,
                    seenFindings,
                    new ProviderTargetFinding(
                        AutopsyCause.NO_POWER,
                        AutopsySeverity.ERROR,
                        AutopsyPhase.RETURN_PENDING,
                        dim,
                        providerPos,
                        face,
                        targetPos,
                        targetBlockName,
                        AutopsyCause.NO_POWER.titleKey(),
                        List.of(),
                        AutopsyCause.NO_POWER.detailKey(),
                        List.of(String.valueOf(energy.stored()), String.valueOf(energy.maxStored())),
                        AutopsyCause.NO_POWER.defaultPriority()
                    )
                );
                sawAnomaly = true;
                continue;
            }

            CapabilityBridge.InventoryProbe inv = CapabilityBridge.probeInventory(level, targetPos, accessSide);
            CapabilityBridge.FluidProbe fluid = CapabilityBridge.probeFluid(level, targetPos, accessSide);
            if (inv.isFull()) {
                addFinding(
                    findings,
                    seenFindings,
                    new ProviderTargetFinding(
                        AutopsyCause.OUTPUT_FULL,
                        AutopsySeverity.ERROR,
                        AutopsyPhase.RETURN_PENDING,
                        dim,
                        providerPos,
                        face,
                        targetPos,
                        targetBlockName,
                        AutopsyCause.OUTPUT_FULL.titleKey(),
                        List.of(),
                        AutopsyCause.OUTPUT_FULL.detailKey(),
                        List.of(String.valueOf(inv.totalItems())),
                        AutopsyCause.OUTPUT_FULL.defaultPriority()
                    )
                );
                sawAnomaly = true;
                continue;
            }
            if (fluid.isFull()) {
                addFinding(
                    findings,
                    seenFindings,
                    new ProviderTargetFinding(
                        AutopsyCause.OUTPUT_FULL,
                        AutopsySeverity.ERROR,
                        AutopsyPhase.RETURN_PENDING,
                        dim,
                        providerPos,
                        face,
                        targetPos,
                        targetBlockName,
                        AutopsyCause.OUTPUT_FULL.titleKey(),
                        List.of(),
                        AutopsyCause.OUTPUT_FULL.detailKey(),
                        List.of(fluid.totalFluidMb() + "mB"),
                        AutopsyCause.OUTPUT_FULL.defaultPriority()
                    )
                );
                sawAnomaly = true;
                continue;
            }

            boolean targetHasProduct = (inv.present() && !inv.isEmpty()) || (fluid.present() && !fluid.isEmpty());
            if (returnBlocked && targetHasProduct) {
                addFinding(
                    findings,
                    seenFindings,
                    new ProviderTargetFinding(
                        AutopsyCause.NO_RETURN_PATH,
                        AutopsySeverity.WARNING,
                        AutopsyPhase.RETURN_PENDING,
                        dim,
                        providerPos,
                        face,
                        targetPos,
                        targetBlockName,
                        AutopsyCause.NO_RETURN_PATH.titleKey(),
                        List.of(),
                        AutopsyCause.NO_RETURN_PATH.detailKey(),
                        List.of(targetBlockName),
                        AutopsyCause.NO_RETURN_PATH.defaultPriority()
                    )
                );
                sawAnomaly = true;
                continue;
            }

            sawNormal = true;
            healthyTargets.add(new HealthyTarget(dim, providerPos, face, targetPos, targetBlockName));
        }

        if (sawAnomaly) {
            return ProviderPhaseBOutcome.ANOMALY;
        }
        if (sawUnloaded) {
            return ProviderPhaseBOutcome.UNLOADED;
        }
        return sawNormal ? ProviderPhaseBOutcome.NORMAL : ProviderPhaseBOutcome.ANOMALY;
    }

    /**
     * Pure read-only replica of AE2's {@code PatternProviderLogic#getCraftingLockedReason()}
     * that NEVER mutates {@code redstoneState} when it is {@link YesNo#UNDECIDED}.
     */
    private static LockCraftingMode readCraftingLockedReasonReadOnly(
        PatternProviderLogicAccessor acc,
        ServerLevel level,
        BlockPos providerPos
    ) {
        IConfigManager config = acc.getConfigManagerField();
        LockCraftingMode configured = config != null
            ? config.getSetting(Settings.LOCK_CRAFTING_MODE)
            : LockCraftingMode.NONE;

        boolean redstoneHigh = readRedstoneStateReadOnly(acc, level, providerPos);
        if (configured == LockCraftingMode.LOCK_WHILE_LOW && !redstoneHigh) {
            return LockCraftingMode.LOCK_WHILE_LOW;
        }
        if (configured == LockCraftingMode.LOCK_WHILE_HIGH && redstoneHigh) {
            return LockCraftingMode.LOCK_WHILE_HIGH;
        }

        UnlockCraftingEvent unlockEvent = acc.getUnlockEvent();
        if (unlockEvent != null) {
            return switch (unlockEvent) {
                case REDSTONE_POWER -> LockCraftingMode.LOCK_WHILE_HIGH;
                case REDSTONE_PULSE -> LockCraftingMode.LOCK_UNTIL_PULSE;
                case RESULT -> LockCraftingMode.LOCK_UNTIL_RESULT;
            };
        }
        return LockCraftingMode.NONE;
    }

    private static boolean readRedstoneStateReadOnly(
        PatternProviderLogicAccessor acc,
        ServerLevel level,
        BlockPos providerPos
    ) {
        YesNo cached = acc.getRedstoneStateField();
        if (cached == YesNo.YES) {
            return true;
        }
        if (cached == YesNo.NO) {
            return false;
        }
        return level.isLoaded(providerPos) && level.hasNeighborSignal(providerPos);
    }

    private static boolean hasReturnInvBacklog(PatternProviderLogicAccessor acc) {
        PatternProviderReturnInventory returnInv = acc.getReturnInventory();
        return returnInv != null && !returnInv.isEmpty();
    }

    private static Set<Direction> resolveActiveSides(PatternProviderLogicHost host, PatternProviderLogicAccessor acc) {
        try {
            Set<Direction> active = acc.invokeGetActiveSides();
            if (active != null && !active.isEmpty()) {
                return new LinkedHashSet<>(active);
            }
        } catch (Throwable ignored) {
        }
        EnumSet<Direction> targets = host != null ? host.getTargets() : null;
        return targets != null ? new LinkedHashSet<>(targets) : Set.of();
    }

    private static void collectPatternProviders(
        CraftingService craftingService,
        @Nullable IPatternDetails pattern,
        Set<PatternProviderLogic> sink
    ) {
        if (pattern == null) {
            return;
        }
        Iterable<ICraftingProvider> providers = craftingService.getProviders(pattern);
        if (providers == null) {
            return;
        }
        for (ICraftingProvider provider : providers) {
            if (provider instanceof PatternProviderLogic logic) {
                sink.add(logic);
                if (sink.size() >= MAX_EVALUATED_PROVIDERS) {
                    return;
                }
            }
        }
    }

    private static ProgressInfo computeProgress(
        CraftingCPUCluster cpu,
        ExecutingCraftingJobAccessor jobAcc,
        String normalizedTarget,
        List<AEKey> matchingWaitingKeys,
        long matchingWaitingAmount,
        List<IPatternDetails> pendingTaskPatterns
    ) {
        GenericStack finalOutput = jobAcc.getFinalOutput();
        if (normalizedTarget.isEmpty()) {
            String keyId = finalOutput != null ? KeyMatcher.formatKeyId(finalOutput.what()) : "";
            String displayName = finalOutput != null ? KeyMatcher.displayName(finalOutput.what(), keyId) : "";
            CraftingJobStatus status = cpu.getJobStatus();
            if (status != null) {
                long total = Math.max(0L, status.totalItems());
                long crafted = Math.max(0L, Math.min(total, status.progress()));
                return new ProgressInfo(keyId, displayName, total, crafted);
            }
            long total = finalOutput != null ? Math.max(0L, finalOutput.amount()) : 0L;
            long remaining = Math.max(0L, jobAcc.getRemainingAmount());
            long crafted = Math.max(0L, total - remaining);
            return new ProgressInfo(keyId, displayName, total, crafted);
        }

        AEKey primaryKey = !matchingWaitingKeys.isEmpty() ? matchingWaitingKeys.get(0) : null;
        if (primaryKey == null && finalOutput != null && KeyMatcher.matches(finalOutput.what(), normalizedTarget)) {
            primaryKey = finalOutput.what();
        }
        if (primaryKey == null) {
            for (IPatternDetails pattern : pendingTaskPatterns) {
                GenericStack primary = pattern.getPrimaryOutput();
                if (primary != null && KeyMatcher.matches(primary.what(), normalizedTarget)) {
                    primaryKey = primary.what();
                    break;
                }
            }
        }

        String displayName = primaryKey != null ? KeyMatcher.displayName(primaryKey, normalizedTarget) : normalizedTarget;
        if (finalOutput != null && KeyMatcher.matches(finalOutput.what(), normalizedTarget)) {
            long total = Math.max(finalOutput.amount(), 0L);
            long remaining = Math.max(0L, jobAcc.getRemainingAmount());
            long crafted = Math.max(0L, total - remaining);
            return new ProgressInfo(normalizedTarget, displayName, total, crafted);
        }

        long stored = primaryKey != null ? Math.max(0L, cpu.craftingLogic.getStored(primaryKey)) : 0L;
        long pending = primaryKey != null ? Math.max(0L, cpu.craftingLogic.getPendingOutputs(primaryKey)) : 0L;
        long remaining = Math.max(matchingWaitingAmount, pending);
        long total = Math.max(stored, stored + remaining);
        return new ProgressInfo(normalizedTarget, displayName, total, stored);
    }

    private static ResourceLocation resolveCpuDimension(CraftingCPUCluster cpu, ServerPlayer player) {
        if (cpu.getLevel() != null) {
            return cpu.getLevel().dimension().location();
        }
        return player.level().dimension().location();
    }

    private static String resolveBlockId(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return "";
        }
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock());
        return key != null ? key.toString() : "";
    }

    private static void addChunkUnloadedFinding(
        List<ProviderTargetFinding> findings,
        Set<FindingKey> seenFindings,
        ResourceLocation dim,
        BlockPos providerPos,
        @Nullable Direction providerFace,
        BlockPos unloadedPos,
        AutopsyPhase phase
    ) {
        addFinding(
            findings,
            seenFindings,
            new ProviderTargetFinding(
                AutopsyCause.CHUNK_UNLOADED,
                AutopsySeverity.ERROR,
                phase,
                dim,
                providerPos,
                providerFace,
                unloadedPos,
                "",
                AutopsyCause.CHUNK_UNLOADED.titleKey(),
                List.of(),
                AutopsyCause.CHUNK_UNLOADED.detailKey(),
                List.of(String.valueOf(unloadedPos.getX() >> 4), String.valueOf(unloadedPos.getZ() >> 4)),
                AutopsyCause.CHUNK_UNLOADED.defaultPriority()
            )
        );
    }

    private static void addFinding(
        List<ProviderTargetFinding> findings,
        Set<FindingKey> seenFindings,
        ProviderTargetFinding finding
    ) {
        FindingKey key = new FindingKey(
            finding.dimensionId(),
            finding.providerPos(),
            finding.providerFace(),
            finding.targetPos(),
            finding.cause()
        );
        if (seenFindings.add(key)) {
            findings.add(finding);
        }
    }

    private enum ProviderPhaseBOutcome {
        NORMAL,
        ANOMALY,
        UNLOADED
    }

    private record ProgressInfo(String targetKeyId, String displayName, long requestedAmount, long craftedAmount) {
    }

    private record HealthyTarget(
        ResourceLocation dimensionId,
        BlockPos providerPos,
        @Nullable Direction providerFace,
        @Nullable BlockPos targetPos,
        String targetBlockName
    ) {
    }

    private record FindingKey(
        ResourceLocation dimensionId,
        BlockPos providerPos,
        @Nullable Direction providerFace,
        @Nullable BlockPos targetPos,
        AutopsyCause cause
    ) {
        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof FindingKey that)) {
                return false;
            }
            return Objects.equals(dimensionId, that.dimensionId)
                && Objects.equals(providerPos, that.providerPos)
                && providerFace == that.providerFace
                && Objects.equals(targetPos, that.targetPos)
                && cause == that.cause;
        }

        @Override
        public int hashCode() {
            return Objects.hash(dimensionId, providerPos, providerFace, targetPos, cause);
        }
    }
}
