package com.oritong.appliedautopsy.api;

import net.minecraft.server.level.ServerPlayer;

/**
 * Server-side bridge implemented by Agent-Server to handle diagnostic requests.
 */
@FunctionalInterface
public interface IServerDiagnoser {
    AutopsyReport diagnose(ServerPlayer player, DiagnoseRequest request);
}
