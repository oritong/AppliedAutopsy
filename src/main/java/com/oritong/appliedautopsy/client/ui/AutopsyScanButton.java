package com.oritong.appliedautopsy.client.ui;

import appeng.client.gui.Icon;
import appeng.client.gui.widgets.IconButton;
import com.mojang.blaze3d.systems.RenderSystem;
import com.oritong.appliedautopsy.api.AutopsyIconSpec;
import com.oritong.appliedautopsy.api.AutopsyLangKeys;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * AE2-native 16x16 left-toolbar button injected at the bottom of {@code CraftingCPUScreen}'s
 * {@code VerticalButtonBar}. Renders {@link AutopsyIconSpec#BTN_SCAN} at strict 1:1 pixels.
 */
public final class AutopsyScanButton extends IconButton {
    public AutopsyScanButton(OnPress onPress) {
        super(onPress);
    }

    @Override
    @Nullable
    protected Icon getIcon() {
        return null;
    }

    @Override
    public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        if (!this.visible) {
            return;
        }

        int yOffset = this.isHovered() ? 1 : 0;
        Icon background = this.isHovered()
            ? Icon.TOOLBAR_BUTTON_BACKGROUND_HOVER
            : this.isFocused()
                ? Icon.TOOLBAR_BUTTON_BACKGROUND_FOCUS
                : Icon.TOOLBAR_BUTTON_BACKGROUND;

        background.getBlitter()
            .dest(this.getX() - 1, this.getY() + yOffset, 18, 20)
            .zOffset(2)
            .blit(guiGraphics);

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0F, 0.0F, 3.0F);
        if (!this.active) {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 0.5F);
        }
        AutopsyIconRenderer.drawIcon(
            guiGraphics,
            AutopsyIconSpec.BTN_SCAN,
            this.getX(),
            this.getY() + 1 + yOffset
        );
        if (!this.active) {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
        guiGraphics.pose().popPose();
    }

    @Override
    public List<Component> getTooltipMessage() {
        return List.of(
            Component.translatable(AutopsyLangKeys.UI_SCAN_BUTTON),
            Component.translatable(AutopsyLangKeys.UI_SCAN_BUTTON_TOOLTIP)
        );
    }
}
