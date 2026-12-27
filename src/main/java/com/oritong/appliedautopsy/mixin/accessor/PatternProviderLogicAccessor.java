package com.oritong.appliedautopsy.mixin.accessor;

import appeng.api.config.YesNo;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IManagedGridNode;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.util.IConfigManager;
import appeng.helpers.patternprovider.PatternProviderLogic;
import appeng.helpers.patternprovider.PatternProviderLogicHost;
import appeng.helpers.patternprovider.PatternProviderReturnInventory;
import appeng.helpers.patternprovider.UnlockCraftingEvent;
import appeng.util.inv.AppEngInternalInventory;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;
import java.util.Set;

/**
 * Strictly read-only accessor & invoker interface for AE2's {@link PatternProviderLogic}.
 */
@Mixin(value = PatternProviderLogic.class, remap = false)
public interface PatternProviderLogicAccessor {
    @Accessor("host")
    PatternProviderLogicHost getHost();

    @Accessor("mainNode")
    IManagedGridNode getMainNode();

    @Accessor("configManager")
    IConfigManager getConfigManagerField();

    @Accessor("patternInventory")
    AppEngInternalInventory getPatternInventory();

    @Accessor("patterns")
    List<IPatternDetails> getPatterns();

    @Accessor("patternInputs")
    Set<AEKey> getPatternInputs();

    @Accessor("sendList")
    List<GenericStack> getSendList();

    @Accessor("sendDirection")
    @Nullable
    Direction getSendDirection();

    @Accessor("returnInv")
    PatternProviderReturnInventory getReturnInventory();

    @Accessor("redstoneState")
    @Nullable
    YesNo getRedstoneStateField();

    @Accessor("unlockEvent")
    @Nullable
    UnlockCraftingEvent getUnlockEvent();

    @Accessor("unlockStack")
    @Nullable
    GenericStack getUnlockStackField();

    @Invoker("getActiveSides")
    Set<Direction> invokeGetActiveSides();
}
