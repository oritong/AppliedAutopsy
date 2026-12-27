package com.oritong.appliedautopsy.mixin.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.me.crafting.AbstractTableRenderer;
import appeng.client.gui.me.crafting.CraftingStatusTableRenderer;
import appeng.menu.me.crafting.CraftingStatusEntry;
import com.oritong.appliedautopsy.client.ui.AutopsyClientUi;
import com.oritong.appliedautopsy.client.ui.AutopsyCraftingScreenHook;
import com.oritong.appliedautopsy.client.ui.AutopsyIconRenderer;
import com.oritong.appliedautopsy.client.ui.AutopsyTableLayoutHook;
import com.oritong.appliedautopsy.client.ui.StagnationTracker;
import net.minecraft.client.gui.GuiGraphics;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Draws the non-textured 4x4 stagnant slot status pip (+1px dark border) in the top-right
 * corner of stagnant cells inside AE2's crafting status table, exposes exact table bounds,
 * and suppresses background table tooltips while the floating autopsy report card is open.
 */
@Mixin(value = AbstractTableRenderer.class, remap = false)
public abstract class AbstractTableRendererMixin<T> implements AutopsyTableLayoutHook {
    @Shadow
    @Final
    protected AEBaseScreen<?> screen;

    @Shadow
    @Final
    private int x;

    @Shadow
    @Final
    private int y;

    @Shadow
    @Final
    private int rows;

    @Override
    public int appliedautopsy$getTableX() {
        return this.x;
    }

    @Override
    public int appliedautopsy$getTableY() {
        return this.y;
    }

    @Override
    public int appliedautopsy$getTableRows() {
        return this.rows;
    }

    @Inject(
        method = "render(Lnet/minecraft/client/gui/GuiGraphics;IILjava/util/List;I)V",
        at = @At(
            value = "FIELD",
            target = "Lappeng/client/gui/me/crafting/AbstractTableRenderer;hoveredStack:Lappeng/client/gui/StackWithBounds;",
            opcode = Opcodes.PUTFIELD
        )
    )
    private void appliedautopsy$drawStagnantIndicators(
        GuiGraphics guiGraphics,
        int mouseX,
        int mouseY,
        List<T> entries,
        int scrollOffset,
        CallbackInfo ci
    ) {
        if (!((Object) this instanceof CraftingStatusTableRenderer)) {
            return;
        }
        if (!(this.screen instanceof AutopsyCraftingScreenHook hook)) {
            return;
        }

        StagnationTracker tracker = hook.appliedautopsy$getTracker();
        if (tracker == null || entries == null || entries.isEmpty()) {
            return;
        }

        for (int row = 0; row < this.rows; row++) {
            for (int col = 0; col < 3; col++) {
                int idx = (row + scrollOffset) * 3 + col;
                if (idx < 0 || idx >= entries.size()) {
                    break;
                }
                T item = entries.get(idx);
                if (!(item instanceof CraftingStatusEntry statusEntry)) {
                    continue;
                }
                StagnationTracker.StagnantInfo stagnant = tracker.getStagnantInfo(statusEntry);
                if (stagnant != null) {
                    int cellX = this.x + col * 68;
                    int cellY = this.y + row * 23;
                    // Top-right corner of the 67x22 crafting cell (6x6 total footprint: 4x4 fill + 1px dark border)
                    AutopsyIconRenderer.drawStagnantIndicator(guiGraphics, cellX + 67 - 6, cellY, stagnant.severity());
                }
            }
        }
    }

    @Inject(
        method = "render(Lnet/minecraft/client/gui/GuiGraphics;IILjava/util/List;I)V",
        at = @At(
            value = "INVOKE",
            target = "Lappeng/client/gui/AEBaseScreen;drawTooltipWithHeader(Lnet/minecraft/client/gui/GuiGraphics;IILjava/util/List;)V"
        ),
        cancellable = true
    )
    private void appliedautopsy$suppressTableTooltipWhenOverlayOpen(
        GuiGraphics guiGraphics,
        int mouseX,
        int mouseY,
        List<T> entries,
        int scrollOffset,
        CallbackInfo ci
    ) {
        if (AutopsyClientUi.isOverlayOpenFor(this.screen)) {
            ci.cancel();
        }
    }
}
