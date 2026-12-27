package com.oritong.appliedautopsy.mixin.accessor;

import appeng.api.networking.IGrid;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import appeng.menu.me.crafting.CraftingCPUMenu;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Strictly read-only accessor for AE2's {@link CraftingCPUMenu}.
 */
@Mixin(value = CraftingCPUMenu.class, remap = false)
public interface CraftingCPUMenuAccessor {
    @Accessor("grid")
    @Nullable
    IGrid getGridField();

    @Accessor("cpu")
    @Nullable
    CraftingCPUCluster getCpu();

    @Accessor("cachedSuspend")
    boolean isCachedSuspend();
}
