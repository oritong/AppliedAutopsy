package com.oritong.appliedautopsy.mixin.accessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Strictly read-only accessor for AE2's package-private {@code ExecutingCraftingJob$TaskProgress}.
 */
@Mixin(targets = "appeng.crafting.execution.ExecutingCraftingJob$TaskProgress", remap = false)
public interface TaskProgressAccessor {
    @Accessor("value")
    long getValue();
}
