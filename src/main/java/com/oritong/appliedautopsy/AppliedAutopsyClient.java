package com.oritong.appliedautopsy;

import com.oritong.appliedautopsy.client.render.AutopsyVisual3D;
import com.oritong.appliedautopsy.client.ui.AutopsyClientUi;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

/**
 * Dedicated client-only bootstrap entrypoint for Applied Autopsy.
 * Wires Visual-2D report receiver hooks and Visual-3D waypoint bridge,
 * keybinds, and world renderer without touching dedicated-server classloading.
 */
@Mod(value = AppliedAutopsy.MOD_ID, dist = Dist.CLIENT)
public final class AppliedAutopsyClient {
    public AppliedAutopsyClient(IEventBus modBus) {
        AutopsyClientUi.register();
        AutopsyVisual3D.register(modBus);
    }
}
