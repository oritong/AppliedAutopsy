package com.oritong.appliedautopsy.client.keybind;

import com.mojang.blaze3d.platform.InputConstants;
import com.oritong.appliedautopsy.api.AutopsyBridges;
import com.oritong.appliedautopsy.api.AutopsyLangKeys;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/**
 * Client keybind declarations and tick consumption for Applied Autopsy 3D waypoints.
 */
public final class AutopsyKeybinds {
    public static final KeyMapping CLEAR_WAYPOINTS = new KeyMapping(
        AutopsyLangKeys.KEYBIND_CLEAR_WAYPOINTS,
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_K,
        AutopsyLangKeys.KEYBIND_CATEGORY
    );

    private AutopsyKeybinds() {
    }

    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(CLEAR_WAYPOINTS);
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        boolean pressed = false;
        while (CLEAR_WAYPOINTS.consumeClick()) {
            pressed = true;
        }
        if (pressed) {
            AutopsyBridges.waypoints().clearWaypoints();
        }
    }
}
