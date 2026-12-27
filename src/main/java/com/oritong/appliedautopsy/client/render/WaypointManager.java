package com.oritong.appliedautopsy.client.render;

import com.oritong.appliedautopsy.api.AutopsyCause;
import com.oritong.appliedautopsy.api.AutopsyConfig;
import com.oritong.appliedautopsy.api.AutopsyLangKeys;
import com.oritong.appliedautopsy.api.IWaypointTargetBridge;
import com.oritong.appliedautopsy.api.ProviderTargetFinding;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Client-side waypoint registry implementing {@link IWaypointTargetBridge}.
 *
 * <p>Enforces cross-dimension isolation (zero misaligned world boxes), TTL expiration,
 * approach + direct gaze auto-clearing, right-click interaction auto-clearing,
 * dimension-change/logout cleanup, and manual clear feedback.
 */
public final class WaypointManager implements IWaypointTargetBridge {
    private static final double GAZE_CLEAR_MAX_DISTANCE_SQR = 6.5 * 6.5;
    private static final double GAZE_CLEAR_MIN_DOT = 0.96;
    private static final int GAZE_CLEAR_REQUIRED_TICKS = 10;
    private static final int MAX_CROSS_DIM_CHAT_LINES = 8;

    private static final WaypointManager INSTANCE = new WaypointManager();

    private final List<ActiveWaypoint> activeWaypoints = new ArrayList<>();
    @Nullable
    private ResourceLocation lastDimensionId;

    private WaypointManager() {
    }

    public static WaypointManager getInstance() {
        return INSTANCE;
    }

    @Override
    public void focusTarget(ProviderTargetFinding finding) {
        if (finding == null) {
            return;
        }
        focusBatch(List.of(finding));
    }

    @Override
    public void focusAll(List<ProviderTargetFinding> findings) {
        if (findings == null || findings.isEmpty()) {
            return;
        }
        focusBatch(findings);
    }

    private void focusBatch(List<ProviderTargetFinding> findings) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) {
            return;
        }

        ResourceLocation currentDim = level.dimension().location();
        long nowMs = System.currentTimeMillis();
        long ttlMs = AutopsyConfig.waypointTtlSeconds() * 1000L;

        Map<WaypointKey, ProviderTargetFinding> sameDimUnique = new LinkedHashMap<>();
        Map<CrossDimKey, ProviderTargetFinding> crossDimUnique = new LinkedHashMap<>();

        for (ProviderTargetFinding finding : findings) {
            if (finding == null) {
                continue;
            }
            if (!finding.dimensionId().equals(currentDim)) {
                BlockPos locatePos = finding.primaryLocatePos();
                CrossDimKey crossKey = new CrossDimKey(finding.dimensionId(), locatePos);
                crossDimUnique.merge(crossKey, finding, WaypointManager::preferHigherPriority);
                continue;
            }
            WaypointKey key = new WaypointKey(
                finding.dimensionId(),
                finding.providerPos(),
                finding.targetPos(),
                finding.cause()
            );
            sameDimUnique.merge(key, finding, WaypointManager::preferHigherPriority);
        }

        synchronized (activeWaypoints) {
            activeWaypoints.clear();
            for (ProviderTargetFinding finding : sameDimUnique.values()) {
                activeWaypoints.add(new ActiveWaypoint(finding, nowMs, ttlMs));
            }
            lastDimensionId = currentDim;
        }

        if (!crossDimUnique.isEmpty()) {
            notifyCrossDimension(player, crossDimUnique.values());
        } else if (!sameDimUnique.isEmpty()) {
            player.displayClientMessage(
                Component.translatable(AutopsyLangKeys.HUD_WAYPOINT_ACTIVE, sameDimUnique.size()),
                true
            );
        }
    }

    private static ProviderTargetFinding preferHigherPriority(
        ProviderTargetFinding existing,
        ProviderTargetFinding incoming
    ) {
        return incoming.priority() > existing.priority() ? incoming : existing;
    }

    private static void notifyCrossDimension(
        LocalPlayer player,
        Iterable<ProviderTargetFinding> crossDimFindings
    ) {
        int emittedChat = 0;
        boolean actionBarSent = false;

        for (ProviderTargetFinding finding : crossDimFindings) {
            BlockPos pos = finding.primaryLocatePos();
            String dimStr = finding.dimensionId().toString();

            if (!actionBarSent) {
                player.displayClientMessage(
                    Component.translatable(
                        AutopsyLangKeys.HUD_WAYPOINT_CROSS_DIM,
                        dimStr,
                        pos.getX(),
                        pos.getY(),
                        pos.getZ()
                    ),
                    true
                );
                actionBarSent = true;
            }

            if (emittedChat < MAX_CROSS_DIM_CHAT_LINES) {
                player.sendSystemMessage(
                    Component.translatable(
                        AutopsyLangKeys.CHAT_CROSS_DIM,
                        dimStr,
                        pos.getX(),
                        pos.getY(),
                        pos.getZ()
                    )
                );
                emittedChat++;
            }
        }
    }

    @Override
    public void clearWaypoints() {
        boolean hadActive;
        synchronized (activeWaypoints) {
            hadActive = !activeWaypoints.isEmpty();
            activeWaypoints.clear();
        }
        if (hadActive) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player != null) {
                player.displayClientMessage(
                    Component.translatable(AutopsyLangKeys.HUD_WAYPOINT_CLEARED),
                    true
                );
            }
        }
    }

    public void clearWaypointsSilent() {
        synchronized (activeWaypoints) {
            activeWaypoints.clear();
            lastDimensionId = null;
        }
    }

    @Override
    public int activeCount() {
        synchronized (activeWaypoints) {
            return activeWaypoints.size();
        }
    }

    /**
     * Returns an immutable snapshot of non-expired active waypoints belonging strictly
     * to {@code currentDimensionId}.
     */
    public List<ActiveWaypoint> snapshotForDimension(ResourceLocation currentDimensionId) {
        if (currentDimensionId == null) {
            return List.of();
        }
        long nowMs = System.currentTimeMillis();
        synchronized (activeWaypoints) {
            if (activeWaypoints.isEmpty()) {
                return List.of();
            }
            List<ActiveWaypoint> snapshot = new ArrayList<>(activeWaypoints.size());
            for (ActiveWaypoint wp : activeWaypoints) {
                if (!wp.isExpired(nowMs) && wp.finding().dimensionId().equals(currentDimensionId)) {
                    snapshot.add(wp);
                }
            }
            return snapshot;
        }
    }

    public void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;

        if (level == null || player == null) {
            clearWaypointsSilent();
            return;
        }

        ResourceLocation currentDim = level.dimension().location();
        long nowMs = System.currentTimeMillis();
        boolean canGazeClear = mc.screen == null;
        Vec3 eyePos = canGazeClear ? player.getEyePosition() : null;
        Vec3 lookVec = canGazeClear ? player.getLookAngle().normalize() : null;

        synchronized (activeWaypoints) {
            if (lastDimensionId != null && !lastDimensionId.equals(currentDim)) {
                activeWaypoints.clear();
                lastDimensionId = currentDim;
                return;
            }
            lastDimensionId = currentDim;

            if (activeWaypoints.isEmpty()) {
                return;
            }

            Iterator<ActiveWaypoint> it = activeWaypoints.iterator();
            while (it.hasNext()) {
                ActiveWaypoint wp = it.next();
                ProviderTargetFinding finding = wp.finding();

                if (!finding.dimensionId().equals(currentDim) || wp.isExpired(nowMs)) {
                    it.remove();
                    continue;
                }

                if (canGazeClear && (isLookingAtBlock(eyePos, lookVec, finding.targetPos())
                    || isLookingAtBlock(eyePos, lookVec, finding.providerPos()))) {
                    wp.incrementLookAtTicks();
                    if (wp.lookAtTicks() >= GAZE_CLEAR_REQUIRED_TICKS) {
                        it.remove();
                    }
                } else {
                    wp.resetLookAtTicks();
                }
            }
        }
    }

    public void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide()) {
            return;
        }
        LocalPlayer localPlayer = Minecraft.getInstance().player;
        if (localPlayer == null || event.getEntity() != localPlayer) {
            return;
        }

        BlockPos clickedPos = event.getPos();
        ResourceLocation dim = event.getLevel().dimension().location();

        synchronized (activeWaypoints) {
            if (activeWaypoints.isEmpty()) {
                return;
            }
            activeWaypoints.removeIf(wp -> {
                ProviderTargetFinding finding = wp.finding();
                if (!finding.dimensionId().equals(dim)) {
                    return false;
                }
                return clickedPos.equals(finding.targetPos()) || clickedPos.equals(finding.providerPos());
            });
        }
    }

    public void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clearWaypointsSilent();
    }

    private static boolean isLookingAtBlock(Vec3 eyePos, Vec3 lookVec, @Nullable BlockPos pos) {
        if (pos == null) {
            return false;
        }
        Vec3 center = Vec3.atCenterOf(pos);
        Vec3 toBlock = center.subtract(eyePos);
        double distSqr = toBlock.lengthSqr();
        if (distSqr > GAZE_CLEAR_MAX_DISTANCE_SQR) {
            return false;
        }
        if (distSqr < 1.0E-4) {
            return true;
        }
        double dot = lookVec.dot(toBlock.normalize());
        return dot >= GAZE_CLEAR_MIN_DOT;
    }

    private record WaypointKey(
        ResourceLocation dimensionId,
        BlockPos providerPos,
        @Nullable BlockPos targetPos,
        AutopsyCause cause
    ) {
    }

    private record CrossDimKey(
        ResourceLocation dimensionId,
        BlockPos locatePos
    ) {
    }

    /**
     * Mutable client-side tracking entry for an active in-world diagnostic waypoint.
     */
    public static final class ActiveWaypoint {
        private final ProviderTargetFinding finding;
        private final long createdAtMs;
        private final long ttlMs;
        private int lookAtTicks;

        public ActiveWaypoint(ProviderTargetFinding finding, long createdAtMs, long ttlMs) {
            this.finding = Objects.requireNonNull(finding, "finding must not be null");
            this.createdAtMs = createdAtMs;
            this.ttlMs = Math.max(1000L, ttlMs);
        }

        public ProviderTargetFinding finding() {
            return finding;
        }

        public long createdAtMs() {
            return createdAtMs;
        }

        public long ttlMs() {
            return ttlMs;
        }

        public boolean isExpired(long nowMs) {
            return nowMs - createdAtMs >= ttlMs;
        }

        public int lookAtTicks() {
            return lookAtTicks;
        }

        void incrementLookAtTicks() {
            lookAtTicks++;
        }

        void resetLookAtTicks() {
            lookAtTicks = 0;
        }
    }
}
