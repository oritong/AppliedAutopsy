package com.oritong.appliedautopsy.mixin.client;

import appeng.client.gui.AEBaseScreen;
import com.oritong.appliedautopsy.client.ui.AutopsyClientUi;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevents background AE2 toolbar/slot tooltips from bleeding through while the floating
 * autopsy report card is open over a crafting CPU screen.
 */
@Mixin(value = AEBaseScreen.class, remap = false)
public abstract class AEBaseScreenTooltipMixin {
    @Inject(method = "renderTooltips(Lnet/minecraft/client/gui/GuiGraphics;II)V", at = @At("HEAD"), cancellable = true)
    private void appliedautopsy$suppressBackgroundTooltips(
        GuiGraphics guiGraphics,
        int mouseX,
        int mouseY,
        CallbackInfo ci
    ) {
        if (AutopsyClientUi.isOverlayOpenFor((AEBaseScreen<?>) (Object) this)) {
            ci.cancel();
        }
    }
}
