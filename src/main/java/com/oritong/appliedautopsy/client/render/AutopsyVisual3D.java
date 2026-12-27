package com.oritong.appliedautopsy.client.render;

import com.oritong.appliedautopsy.api.AutopsyBridges;
import com.oritong.appliedautopsy.client.keybind.AutopsyKeybinds;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Clean client-only registration entrypoint for Applied Autopsy's Visual-3D subsystem
 * (waypoint bridge, 3D world overlay renderer, lifecycle hooks, and keybinds).
 */
public final class AutopsyVisual3D {
    private static final AtomicBoolean REGISTERED = new AtomicBoolean(false);

    private AutopsyVisual3D() {
    }

    /**
     * Binds {@link WaypointManager} into {@link AutopsyBridges} and attaches all mod-bus
     * and game-bus client listeners. Safe against duplicate calls.
     */
    public static void register(IEventBus modBus) {
        Objects.requireNonNull(modBus, "modBus must not be null");
        if (!REGISTERED.compareAndSet(false, true)) {
            return;
        }

        WaypointManager manager = WaypointManager.getInstance();
        AutopsyBridges.setWaypointBridge(manager);

        modBus.addListener(RegisterKeyMappingsEvent.class, AutopsyKeybinds::onRegisterKeyMappings);

        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, AutopsyWorldRenderer::onRenderLevelStage);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, manager::onClientTick);
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickBlock.class, manager::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, manager::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, AutopsyKeybinds::onClientTick);
    }
}
