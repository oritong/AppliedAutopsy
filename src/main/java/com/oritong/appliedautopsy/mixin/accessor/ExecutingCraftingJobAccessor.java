package com.oritong.appliedautopsy.mixin.accessor;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.GenericStack;
import appeng.crafting.CraftingLink;
import appeng.crafting.execution.ElapsedTimeTracker;
import appeng.crafting.execution.ExecutingCraftingJob;
import appeng.crafting.inv.ListCraftingInventory;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/**
 * Strictly read-only accessor for AE2's {@link ExecutingCraftingJob}.
 * Values in {@link #getTasks()} are package-private {@code TaskProgress} instances;
 * cast them to {@link TaskProgressAccessor} to read {@code value}.
 */
@Mixin(value = ExecutingCraftingJob.class, remap = false)
public interface ExecutingCraftingJobAccessor {
    @Accessor("link")
    @Nullable
    CraftingLink getLink();

    @Accessor("waitingFor")
    ListCraftingInventory getWaitingFor();

    @Accessor("tasks")
    Map<IPatternDetails, ?> getTasks();

    @Accessor("timeTracker")
    ElapsedTimeTracker getTimeTracker();

    @Accessor("finalOutput")
    @Nullable
    GenericStack getFinalOutput();

    @Accessor("remainingAmount")
    long getRemainingAmount();

    @Accessor("playerId")
    @Nullable
    Integer getPlayerId();

    @Accessor("suspended")
    boolean isSuspended();
}
