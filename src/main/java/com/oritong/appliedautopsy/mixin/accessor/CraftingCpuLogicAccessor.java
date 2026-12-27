package com.oritong.appliedautopsy.mixin.accessor;

import appeng.crafting.execution.CraftingCpuLogic;
import appeng.crafting.execution.ExecutingCraftingJob;
import appeng.crafting.inv.ListCraftingInventory;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Strictly read-only accessor for AE2's {@link CraftingCpuLogic}.
 */
@Mixin(value = CraftingCpuLogic.class, remap = false)
public interface CraftingCpuLogicAccessor {
    @Accessor("cluster")
    CraftingCPUCluster getCluster();

    @Accessor("job")
    @Nullable
    ExecutingCraftingJob getJob();

    @Accessor("inventory")
    ListCraftingInventory getInternalInventory();

    @Accessor("cantStoreItems")
    boolean getCantStoreItems();

    @Accessor("lastModifiedOnTick")
    long getLastModifiedOnTickField();
}
