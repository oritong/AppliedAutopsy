package com.oritong.appliedautopsy.client.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.oritong.appliedautopsy.api.AutopsyIconSpec;
import com.oritong.appliedautopsy.api.AutopsySeverity;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Pixel-exact 2D renderer for Applied Autopsy's 16x16 icons, vertical-strip animations,
 * non-textured 4x4 stagnant slot pips, and AE2-native beveled chrome.
 *
 * <p>Every icon is blitted at strict 1:1 integer pixel scale ({@code 16x16}) by sampling a single
 * frame slice from its vertical strip using {@link AutopsyIconSpec#vOffset(int)}.
 */
public final class AutopsyIconRenderer {
    // AE2-native silver-gray & dark recessed UI palette
    public static final int COLOR_OUTER_BORDER = 0xFF1B1B22;
    public static final int COLOR_PANEL_BG = 0xFFC6C6C6;
    public static final int COLOR_BEVEL_LIGHT = 0xFFFFFFFF;
    public static final int COLOR_BEVEL_SHADOW = 0xFF555555;
    public static final int COLOR_RECESSED_BG = 0xFF2B2B33;
    public static final int COLOR_LIST_BG = 0xFF22222A;
    public static final int COLOR_LIST_ROW_A = 0xFF2B2B33;
    public static final int COLOR_LIST_ROW_B = 0xFF26262E;
    public static final int COLOR_LIST_ROW_HOVER = 0xFF363645;
    public static final int COLOR_TEXT_DARK = 0xFF282832;
    public static final int COLOR_TEXT_MUTED_DARK = 0xFF545464;
    public static final int COLOR_TEXT_LIGHT = 0xFFEAEAF2;
    public static final int COLOR_TEXT_SUB = 0xFFB4B8C8;
    public static final int COLOR_TEXT_DIM = 0xFF8B90A6;
    public static final int COLOR_FLUIX_BG = 0xFF4A347A;
    public static final int COLOR_FLUIX_TEXT = 0xFFE6D1FF;
    public static final int COLOR_BTN_BG = 0xFFB8B8C0;
    public static final int COLOR_BTN_HOVER = 0xFFD2D4DF;
    public static final int COLOR_BTN_DISABLED = 0xFF9A9AA2;

    private AutopsyIconRenderer() {
    }

    /**
     * Returns the current tick counter used to advance {@code .png.mcmeta} strip frames at 20 TPS.
     */
    public static long currentGameTicks() {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.level != null) {
            return mc.level.getGameTime();
        }
        return Util.getMillis() / 50L;
    }

    /**
     * Draws a single 16x16 frame from {@code spec}'s vertical strip at strict 1:1 integer pixels.
     */
    public static void drawIcon(GuiGraphics guiGraphics, AutopsyIconSpec spec, int x, int y) {
        int frame = spec.resolveFrame(currentGameTicks());
        drawIconFrame(guiGraphics, spec, frame, x, y);
    }

    /**
     * Draws an explicit 0-based frame from {@code spec}'s vertical strip at strict 1:1 integer pixels.
     */
    public static void drawIconFrame(GuiGraphics guiGraphics, AutopsyIconSpec spec, int frame, int x, int y) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        guiGraphics.blit(
            spec.texture(),
            x,
            y,
            0.0F,
            (float) spec.vOffset(frame),
            AutopsyIconSpec.FRAME_SIZE,
            AutopsyIconSpec.FRAME_SIZE,
            spec.textureWidth(),
            spec.textureHeight()
        );
    }

    /**
     * Draws the non-textured stagnant slot status pip via {@link GuiGraphics#fill}:
     * a 4x4 solid severity fill surrounded by a 1px dark border (6x6 total footprint).
     */
    public static void drawStagnantIndicator(GuiGraphics guiGraphics, int x, int y, AutopsySeverity severity) {
        guiGraphics.pose().pushPose();
        // Render above 3D block item models (which occupy ~z=150..200) and below tooltips (~z=400).
        guiGraphics.pose().translate(0.0F, 0.0F, 260.0F);
        guiGraphics.fill(x, y, x + 6, y + 6, AutopsySeverity.INDICATOR_BORDER_ARGB);
        guiGraphics.fill(x + 1, y + 1, x + 5, y + 5, severity.argbOpaque());
        guiGraphics.pose().popPose();
    }

    /**
     * Draws a compact 4x4 colored pip with a 1px dark outline at the current Z plane (for summary bars).
     */
    public static void drawInlinePip(GuiGraphics guiGraphics, int x, int y, int argbColor) {
        guiGraphics.fill(x, y, x + 6, y + 6, AutopsySeverity.INDICATOR_BORDER_ARGB);
        guiGraphics.fill(x + 1, y + 1, x + 5, y + 5, argbColor);
    }

    /**
     * Draws an AE2-style raised silver-gray beveled panel with a crisp 1px outer dark frame.
     */
    public static void drawBeveledPanel(GuiGraphics guiGraphics, int x, int y, int width, int height) {
        // Subtle drop shadow
        guiGraphics.fill(x + 2, y + 2, x + width + 2, y + height + 2, 0x60000000);
        // 1px dark outer border
        guiGraphics.fill(x, y, x + width, y + height, COLOR_OUTER_BORDER);
        // Silver fill
        guiGraphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, COLOR_PANEL_BG);
        // Top & left highlight bevel
        guiGraphics.fill(x + 1, y + 1, x + width - 2, y + 2, COLOR_BEVEL_LIGHT);
        guiGraphics.fill(x + 1, y + 1, x + 2, y + height - 2, COLOR_BEVEL_LIGHT);
        // Bottom & right shadow bevel
        guiGraphics.fill(x + 2, y + height - 2, x + width - 1, y + height - 1, COLOR_BEVEL_SHADOW);
        guiGraphics.fill(x + width - 2, y + 2, x + width - 1, y + height - 1, COLOR_BEVEL_SHADOW);
    }

    /**
     * Draws an AE2-style recessed dark box (top/left dark shadow, bottom/right bright edge).
     */
    public static void drawRecessedBox(GuiGraphics guiGraphics, int x, int y, int width, int height, int fillArgb) {
        guiGraphics.fill(x, y, x + width, y + height, COLOR_BEVEL_SHADOW);
        guiGraphics.fill(x + 1, y + height - 1, x + width, y + height, COLOR_BEVEL_LIGHT);
        guiGraphics.fill(x + width - 1, y + 1, x + width, y + height, COLOR_BEVEL_LIGHT);
        guiGraphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, fillArgb);
    }

    /**
     * Draws an AE2-style beveled flat button with hover/disabled states.
     */
    public static void drawBeveledButton(
        GuiGraphics guiGraphics,
        int x,
        int y,
        int width,
        int height,
        boolean hovered,
        boolean enabled
    ) {
        int bg = !enabled ? COLOR_BTN_DISABLED : (hovered ? COLOR_BTN_HOVER : COLOR_BTN_BG);
        guiGraphics.fill(x, y, x + width, y + height, COLOR_OUTER_BORDER);
        guiGraphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, bg);
        int topColor = enabled ? COLOR_BEVEL_LIGHT : 0xFFB0B0B8;
        int botColor = enabled ? COLOR_BEVEL_SHADOW : 0xFF6A6A74;
        guiGraphics.fill(x + 1, y + 1, x + width - 2, y + 2, topColor);
        guiGraphics.fill(x + 1, y + 1, x + 2, y + height - 2, topColor);
        guiGraphics.fill(x + 2, y + height - 2, x + width - 1, y + height - 1, botColor);
        guiGraphics.fill(x + width - 2, y + 2, x + width - 1, y + height - 1, botColor);
    }
}
