package com.oritong.appliedautopsy.mixin.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.me.crafting.AbstractTableRenderer;
import appeng.client.gui.me.crafting.CraftingStatusTableRenderer;
import appeng.menu.me.crafting.CraftingStatusEntry;
import com.oritong.appliedautopsy.client.ui.AutopsyClientUi;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Appends concise stagnation diagnostic hints to AE2's native crafting status cell tooltip
 * without altering AE2's standard stored/crafting/scheduled lines.
 */
@Mixin(value = CraftingStatusTableRenderer.class, remap = false)
public abstract class CraftingStatusTableRendererMixin extends AbstractTableRenderer<CraftingStatusEntry> {
    protected CraftingStatusTableRendererMixin(AEBaseScreen<?> screen, int x, int y, int rows) {
        super(screen, x, y, rows);
    }

    @Inject(
        method = "getEntryTooltip(Lappeng/menu/me/crafting/CraftingStatusEntry;)Ljava/util/List;",
        at = @At("RETURN"),
        cancellable = true
    )
    private void appliedautopsy$appendStagnantTooltip(
        CraftingStatusEntry entry,
        CallbackInfoReturnable<List<Component>> cir
    ) {
        List<Component> original = cir.getReturnValue();
        if (original == null) {
            return;
        }
        List<Component> updated = AutopsyClientUi.appendStagnantTooltip(this.screen, entry, original);
        if (updated != original) {
            cir.setReturnValue(updated);
        }
    }
}
