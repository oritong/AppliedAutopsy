package com.oritong.appliedautopsy.client.ui;

import appeng.menu.me.crafting.CraftingStatusEntry;
import org.jetbrains.annotations.Nullable;

/**
 * Internal client UI hook implemented by {@code CraftingCPUScreenMixin}.
 */
public interface AutopsyCraftingScreenHook {
    StagnationTracker appliedautopsy$getTracker();

    AutopsyReportOverlay appliedautopsy$getOverlay();

    void appliedautopsy$triggerDiagnose(String targetKeyId, boolean forceRefresh);

    @Nullable
    CraftingStatusEntry appliedautopsy$findEntryAt(double mouseX, double mouseY);
}
