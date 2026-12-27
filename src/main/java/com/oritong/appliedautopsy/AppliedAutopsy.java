package com.oritong.appliedautopsy;

import com.oritong.appliedautopsy.api.AutopsyConfig;
import com.oritong.appliedautopsy.network.AutopsyNetwork;
import com.oritong.appliedautopsy.server.ServerAutopsyService;
import com.oritong.chocomocha_core.platform.neoforge.NeoForgeCoreBootstrap;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(AppliedAutopsy.MOD_ID)
public final class AppliedAutopsy {
    public static final String MOD_ID = "appliedautopsy";
    public static final String MOD_NAME = "Applied Autopsy";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_NAME);

    public AppliedAutopsy(IEventBus modBus, ModContainer container) {
        NeoForgeCoreBootstrap.registerMod(MOD_ID, modBus, container);
        AutopsyConfig.init();
        AutopsyNetwork.init();
        ServerAutopsyService.register();
        LOGGER.info("{} initialized", MOD_NAME);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
