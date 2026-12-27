package com.oritong.appliedautopsy.client.ui;

import appeng.client.gui.me.crafting.CraftingCPUScreen;
import com.mojang.blaze3d.systems.RenderSystem;
import com.oritong.appliedautopsy.api.AutopsyBridges;
import com.oritong.appliedautopsy.api.AutopsyConfig;
import com.oritong.appliedautopsy.api.AutopsyIconSpec;
import com.oritong.appliedautopsy.api.AutopsyLangKeys;
import com.oritong.appliedautopsy.api.AutopsyReport;
import com.oritong.appliedautopsy.api.AutopsySeverity;
import com.oritong.appliedautopsy.api.ParallelSummary;
import com.oritong.appliedautopsy.api.ProviderTargetFinding;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Floating AE2-native diagnostic report card rendered over {@link CraftingCPUScreen}.
 *
 * <p>Clamped strictly inside the crafting screen's horizontal bounds so it never overlaps
 * right-hand JEI/EMI panels. All 16x16 icons are rendered at 1:1 integer pixel scale.
 */
public final class AutopsyReportOverlay {
    private static final int TARGET_WIDTH = 232;
    private static final int TARGET_HEIGHT = 178;
    private static final int PAD = 5;
    private static final int HEADER_HEIGHT = 24;
    private static final int SUMMARY_HEIGHT = 17;
    private static final int FOOTER_HEIGHT = 20;
    private static final int ROW_HEIGHT = 34;
    private static final int SCROLLBAR_WIDTH = 6;
    private static final int CLOSE_BTN_SIZE = 12;
    private static final int LOCATE_BTN_SIZE = 18;
    private static final int WHEEL_STEP_PX = 17;

    private final CraftingCPUScreen<?> screen;

    private boolean open = false;
    private boolean loading = false;
    private String currentTargetKeyId = "";
    @Nullable
    private AutopsyReport report;

    private int scrollOffsetPx = 0;
    private boolean draggingScrollbar = false;
    private int dragStartOffsetPx = 0;
    private double dragStartMouseY = 0.0;

    // Cached layout bounds updated every render / before input handling
    private int cardX;
    private int cardY;
    private int cardW;
    private int cardH;
    private int closeBtnX;
    private int closeBtnY;
    private int summaryX;
    private int summaryY;
    private int summaryW;
    private int listX;
    private int listY;
    private int listW;
    private int listH;
    private int contentW;
    private int locateAllX;
    private int locateAllY;
    private int locateAllW;
    private int rescanX;
    private int rescanY;
    private int rescanW;

    public AutopsyReportOverlay(CraftingCPUScreen<?> screen) {
        this.screen = screen;
    }

    public boolean isOpen() {
        return open;
    }

    public String currentTargetKeyId() {
        return currentTargetKeyId;
    }

    public void openLoading(String targetKeyId) {
        this.currentTargetKeyId = targetKeyId != null ? targetKeyId : "";
        this.open = true;
        this.loading = true;
        this.scrollOffsetPx = 0;
        this.draggingScrollbar = false;
    }

    public void markLoading() {
        this.loading = true;
        this.draggingScrollbar = false;
    }

    public void onReportReceived(AutopsyReport incoming) {
        if (!this.open && !this.loading) {
            return;
        }
        this.report = incoming;
        this.currentTargetKeyId = incoming.targetKeyId();
        this.loading = false;
        this.scrollOffsetPx = clampScroll(this.scrollOffsetPx);
    }

    public void close() {
        this.open = false;
        this.loading = false;
        this.draggingScrollbar = false;
    }

    public void reset() {
        close();
        this.report = null;
        this.currentTargetKeyId = "";
        this.scrollOffsetPx = 0;
    }

    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        if (!open) {
            return;
        }
        recomputeLayout();

        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        List<Component> pendingTooltip = null;

        guiGraphics.pose().pushPose();
        // Elevated above AE2 screen widgets/items (z <= 260) while keeping Vanilla tooltips (z=400) strictly above.
        guiGraphics.pose().translate(0.0F, 0.0F, 300.0F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // Subtle dim over the main crafting panel bounds only (never touches JEI/EMI zone)
        int guiLeft = screen.getGuiLeft();
        int guiTop = screen.getGuiTop();
        guiGraphics.fill(guiLeft, guiTop, guiLeft + screen.getXSize(), guiTop + screen.getYSize(), 0x55121218);

        // Main AE2 beveled report card frame
        AutopsyIconRenderer.drawBeveledPanel(guiGraphics, cardX, cardY, cardW, cardH);

        // 1. Header bar
        pendingTooltip = renderHeader(guiGraphics, font, mouseX, mouseY);

        // 2. Parallel provider summary bar
        List<Component> summaryTooltip = renderSummaryBar(guiGraphics, font, mouseX, mouseY);
        if (pendingTooltip == null) {
            pendingTooltip = summaryTooltip;
        }

        // 3. Scrollable anomaly list
        List<Component> listTooltip = renderAnomalyList(guiGraphics, font, mouseX, mouseY);
        if (pendingTooltip == null) {
            pendingTooltip = listTooltip;
        }

        // 4. Footer actions ([Locate All] & [Rescan])
        renderFooter(guiGraphics, font, mouseX, mouseY);

        guiGraphics.pose().popPose();

        // Render hover tooltip cleanly above the card without scissor clipping
        if (pendingTooltip != null && !pendingTooltip.isEmpty()) {
            guiGraphics.renderComponentTooltip(font, pendingTooltip, mouseX, mouseY);
        }
    }

    @Nullable
    private List<Component> renderHeader(GuiGraphics guiGraphics, Font font, int mouseX, int mouseY) {
        List<Component> tooltip = null;

        // Mod icon (1:1 16x16 integer pixels)
        AutopsyIconRenderer.drawIcon(guiGraphics, AutopsyIconSpec.MOD_ICON, cardX + PAD + 1, cardY + PAD + 2);

        // Close button [x]
        boolean closeHover = isInside(mouseX, mouseY, closeBtnX, closeBtnY, CLOSE_BTN_SIZE, CLOSE_BTN_SIZE);
        AutopsyIconRenderer.drawBeveledButton(
            guiGraphics,
            closeBtnX,
            closeBtnY,
            CLOSE_BTN_SIZE,
            CLOSE_BTN_SIZE,
            closeHover,
            true
        );
        drawPixelCross(
            guiGraphics,
            closeBtnX + 3,
            closeBtnY + 3,
            closeHover ? 0xFF8C1D28 : AutopsyIconRenderer.COLOR_TEXT_DARK
        );
        if (closeHover) {
            tooltip = List.of(Component.translatable(AutopsyLangKeys.UI_REPORT_CLOSE));
        }

        // Optional subtle mock badge when mock mode is active
        int rightLimitX = closeBtnX - 4;
        if (AutopsyConfig.enableMockClientData()) {
            Component mockLabel = Component.translatable(AutopsyLangKeys.UI_REPORT_MOCK_BADGE);
            int badgeW = font.width(mockLabel) + 6;
            int badgeX = rightLimitX - badgeW;
            int badgeY = cardY + PAD + 1;
            guiGraphics.fill(badgeX, badgeY, badgeX + badgeW, badgeY + 11, AutopsyIconRenderer.COLOR_FLUIX_BG);
            guiGraphics.drawString(
                font,
                mockLabel,
                badgeX + 3,
                badgeY + 2,
                AutopsyIconRenderer.COLOR_FLUIX_TEXT,
                false
            );
            rightLimitX = badgeX - 4;
        }

        // Title & subtle sub-status line
        int titleX = cardX + PAD + 21;
        int maxTitleW = Math.max(24, rightLimitX - titleX);
        Component fullTitle = resolveHeaderTitle();
        String clippedTitle = clipText(font, fullTitle.getString(), maxTitleW);
        guiGraphics.drawString(font, clippedTitle, titleX, cardY + PAD + 1, AutopsyIconRenderer.COLOR_TEXT_DARK, false);

        Component subLine = resolveHeaderSubtitle();
        int maxSubW = Math.max(24, (closeBtnX - 4) - titleX);
        String clippedSub = clipText(font, subLine.getString(), maxSubW);
        guiGraphics.drawString(
            font,
            clippedSub,
            titleX,
            cardY + PAD + 11,
            AutopsyIconRenderer.COLOR_TEXT_MUTED_DARK,
            false
        );

        return tooltip;
    }

    @Nullable
    private List<Component> renderSummaryBar(GuiGraphics guiGraphics, Font font, int mouseX, int mouseY) {
        AutopsyIconRenderer.drawRecessedBox(
            guiGraphics,
            summaryX,
            summaryY,
            summaryW,
            SUMMARY_HEIGHT,
            AutopsyIconRenderer.COLOR_RECESSED_BG
        );

        ParallelSummary summary = report != null ? report.summary() : ParallelSummary.EMPTY;

        int colW = (summaryW - 8) / 3;
        int baseX = summaryX + 5;
        int pipY = summaryY + 5;
        int textY = summaryY + 4;

        // Normal count (Green pip)
        AutopsyIconRenderer.drawInlinePip(guiGraphics, baseX, pipY, AutopsySeverity.OK.argbOpaque());
        String normalStr = clipText(
            font,
            Component.translatable(AutopsyLangKeys.SUMMARY_NORMAL, summary.normalCount()).getString(),
            colW - 10
        );
        guiGraphics.drawString(font, normalStr, baseX + 9, textY, AutopsyIconRenderer.COLOR_TEXT_LIGHT, false);

        // Anomaly count (Red/Yellow pip)
        int col2X = baseX + colW;
        int anomalyPipColor = summary.anomalyCount() > 0
            ? AutopsySeverity.ERROR.argbOpaque()
            : AutopsySeverity.WARNING.argbOpaque();
        AutopsyIconRenderer.drawInlinePip(guiGraphics, col2X, pipY, anomalyPipColor);
        String anomalyStr = clipText(
            font,
            Component.translatable(AutopsyLangKeys.SUMMARY_ANOMALY, summary.anomalyCount()).getString(),
            colW - 10
        );
        guiGraphics.drawString(font, anomalyStr, col2X + 9, textY, AutopsyIconRenderer.COLOR_TEXT_LIGHT, false);

        // Unloaded count (Fluix Purple pip)
        int col3X = baseX + colW * 2;
        int unloadedPipColor = 0xFF000000 | AutopsySeverity.PROVIDER_OUTLINE_RGB;
        AutopsyIconRenderer.drawInlinePip(guiGraphics, col3X, pipY, unloadedPipColor);
        String unloadedStr = clipText(
            font,
            Component.translatable(AutopsyLangKeys.SUMMARY_UNLOADED, summary.unloadedCount()).getString(),
            Math.max(16, (summaryX + summaryW - 4) - (col3X + 9))
        );
        guiGraphics.drawString(font, unloadedStr, col3X + 9, textY, AutopsyIconRenderer.COLOR_TEXT_LIGHT, false);

        if (isInside(mouseX, mouseY, summaryX, summaryY, summaryW, SUMMARY_HEIGHT)) {
            return List.of(
                Component.translatable(
                    AutopsyLangKeys.SUMMARY_BAR,
                    summary.normalCount(),
                    summary.anomalyCount(),
                    summary.unloadedCount()
                )
            );
        }
        return null;
    }

    @Nullable
    private List<Component> renderAnomalyList(GuiGraphics guiGraphics, Font font, int mouseX, int mouseY) {
        AutopsyIconRenderer.drawRecessedBox(
            guiGraphics,
            listX,
            listY,
            listW,
            listH,
            AutopsyIconRenderer.COLOR_LIST_BG
        );

        if (loading) {
            Component loadingText = Component.translatable(AutopsyLangKeys.UI_REPORT_LOADING);
            int totalW = 16 + 4 + font.width(loadingText);
            int startX = listX + (listW - totalW) / 2;
            int centerY = listY + (listH - 16) / 2;
            AutopsyIconRenderer.drawIcon(guiGraphics, AutopsyIconSpec.BTN_SCAN, startX, centerY);
            guiGraphics.drawString(
                font,
                loadingText,
                startX + 20,
                centerY + 4,
                AutopsyIconRenderer.COLOR_TEXT_SUB,
                false
            );
            return null;
        }

        List<ProviderTargetFinding> findings = report != null ? report.findings() : List.of();
        if (findings.isEmpty()) {
            Component emptyText = Component.translatable(AutopsyLangKeys.UI_REPORT_EMPTY);
            int tw = font.width(emptyText);
            guiGraphics.drawString(
                font,
                emptyText,
                listX + (listW - tw) / 2,
                listY + (listH - font.lineHeight) / 2,
                AutopsyIconRenderer.COLOR_TEXT_SUB,
                false
            );
            return null;
        }

        scrollOffsetPx = clampScroll(scrollOffsetPx);
        boolean mouseInViewport = isInside(mouseX, mouseY, listX + 1, listY + 1, contentW, listH - 2);
        List<Component> hoveredTooltip = null;

        guiGraphics.enableScissor(listX + 1, listY + 1, listX + 1 + contentW, listY + listH - 1);
        try {
            int startY = listY + 1 - scrollOffsetPx;
            for (int i = 0; i < findings.size(); i++) {
                int rowY = startY + i * ROW_HEIGHT;
                if (rowY + ROW_HEIGHT < listY + 1) {
                    continue;
                }
                if (rowY > listY + listH - 1) {
                    break;
                }

                ProviderTargetFinding finding = findings.get(i);
                int rowX = listX + 1;
                boolean rowHover = mouseInViewport && isInside(mouseX, mouseY, rowX, rowY, contentW, ROW_HEIGHT);

                int rowBg = rowHover
                    ? AutopsyIconRenderer.COLOR_LIST_ROW_HOVER
                    : ((i & 1) == 0 ? AutopsyIconRenderer.COLOR_LIST_ROW_A : AutopsyIconRenderer.COLOR_LIST_ROW_B);
                guiGraphics.fill(rowX, rowY, rowX + contentW, rowY + ROW_HEIGHT - 1, rowBg);
                // Bottom divider
                guiGraphics.fill(rowX, rowY + ROW_HEIGHT - 1, rowX + contentW, rowY + ROW_HEIGHT, 0xFF1A1A22);
                // Left 2px severity indicator strip
                guiGraphics.fill(rowX, rowY, rowX + 2, rowY + ROW_HEIGHT - 1, finding.severity().argbOpaque());

                // Cause animated icon (strict 1:1 16x16 pixels)
                AutopsyIconRenderer.drawIcon(guiGraphics, finding.icon(), rowX + 5, rowY + 9);

                // Row [Locate] button (18x18 chrome containing strict 16x16 BTN_LOCATE)
                int locBtnX = rowX + contentW - LOCATE_BTN_SIZE - 3;
                int locBtnY = rowY + (ROW_HEIGHT - LOCATE_BTN_SIZE) / 2;
                boolean locHover = mouseInViewport
                    && isInside(mouseX, mouseY, locBtnX, locBtnY, LOCATE_BTN_SIZE, LOCATE_BTN_SIZE);
                AutopsyIconRenderer.drawBeveledButton(
                    guiGraphics,
                    locBtnX,
                    locBtnY,
                    LOCATE_BTN_SIZE,
                    LOCATE_BTN_SIZE,
                    locHover,
                    true
                );
                AutopsyIconRenderer.drawIcon(guiGraphics, AutopsyIconSpec.BTN_LOCATE, locBtnX + 1, locBtnY + 1);

                // 3-line crisp integer-scale text block (no fractional font scaling!)
                int textX = rowX + 24;
                int maxTextW = Math.max(24, locBtnX - textX - 4);

                Component titleComp = translateWithArgs(finding.titleKey(), finding.titleArgs());
                Component detailComp = translateWithArgs(finding.detailKey(), finding.detailArgs());
                BlockPos pos = finding.primaryLocatePos();
                Component coordsComp = Component.translatable(
                    AutopsyLangKeys.UI_REPORT_COORDS,
                    pos.getX(),
                    pos.getY(),
                    pos.getZ()
                );
                String targetSuffix = finding.targetBlockName().isBlank()
                    ? Component.translatable(AutopsyLangKeys.UI_REPORT_NO_TARGET).getString()
                    : shortenBlockName(finding.targetBlockName());
                String line3 = coordsComp.getString() + " · " + targetSuffix;

                guiGraphics.drawString(
                    font,
                    clipText(font, titleComp.getString(), maxTextW),
                    textX,
                    rowY + 3,
                    AutopsyIconRenderer.COLOR_TEXT_LIGHT,
                    false
                );
                guiGraphics.drawString(
                    font,
                    clipText(font, detailComp.getString(), maxTextW),
                    textX,
                    rowY + 13,
                    AutopsyIconRenderer.COLOR_TEXT_SUB,
                    false
                );
                guiGraphics.drawString(
                    font,
                    clipText(font, line3, maxTextW),
                    textX,
                    rowY + 23,
                    AutopsyIconRenderer.COLOR_TEXT_DIM,
                    false
                );

                if (locHover) {
                    hoveredTooltip = List.of(
                        Component.translatable(AutopsyLangKeys.UI_REPORT_LOCATE),
                        coordsComp.copy().withStyle(ChatFormatting.GRAY)
                    );
                } else if (rowHover) {
                    hoveredTooltip = buildRowTooltip(finding, titleComp, detailComp, coordsComp);
                }
            }
        } finally {
            guiGraphics.disableScissor();
        }

        renderScrollbar(guiGraphics, mouseX, mouseY);
        return hoveredTooltip;
    }

    private void renderScrollbar(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        int trackX = listX + listW - SCROLLBAR_WIDTH - 1;
        int trackY = listY + 1;
        int trackH = listH - 2;
        guiGraphics.fill(trackX, trackY, trackX + SCROLLBAR_WIDTH, trackY + trackH, 0xFF1A1A22);

        int maxScroll = getMaxScrollPx();
        if (maxScroll <= 0) {
            return;
        }

        int totalContentH = getTotalContentHeightPx();
        int thumbH = Math.max(16, (int) Math.round((double) trackH * trackH / totalContentH));
        int travel = Math.max(1, trackH - thumbH);
        int thumbY = trackY + (int) Math.round((double) scrollOffsetPx / maxScroll * travel);
        boolean hovered = draggingScrollbar || isInside(mouseX, mouseY, trackX, thumbY, SCROLLBAR_WIDTH, thumbH);
        int thumbColor = hovered ? 0xFFA5AAC0 : 0xFF73778C;
        guiGraphics.fill(trackX + 1, thumbY, trackX + SCROLLBAR_WIDTH - 1, thumbY + thumbH, thumbColor);
    }

    private void renderFooter(GuiGraphics guiGraphics, Font font, int mouseX, int mouseY) {
        boolean hasFindings = !loading && report != null && !report.isEmpty();

        // [Locate All]
        boolean locateAllHover = hasFindings
            && isInside(mouseX, mouseY, locateAllX, locateAllY, locateAllW, FOOTER_HEIGHT);
        AutopsyIconRenderer.drawBeveledButton(
            guiGraphics,
            locateAllX,
            locateAllY,
            locateAllW,
            FOOTER_HEIGHT,
            locateAllHover,
            hasFindings
        );
        Component locateAllText = Component.translatable(AutopsyLangKeys.UI_REPORT_LOCATE_ALL);
        int locContentW = 16 + 3 + font.width(locateAllText);
        int locStartX = locateAllX + Math.max(3, (locateAllW - locContentW) / 2);
        if (!hasFindings) {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 0.45F);
        }
        AutopsyIconRenderer.drawIcon(guiGraphics, AutopsyIconSpec.BTN_LOCATE, locStartX, locateAllY + 2);
        if (!hasFindings) {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
        guiGraphics.drawString(
            font,
            clipText(font, locateAllText.getString(), Math.max(12, locateAllW - 23)),
            locStartX + 19,
            locateAllY + 6,
            hasFindings ? AutopsyIconRenderer.COLOR_TEXT_DARK : 0xFF5A5A64,
            false
        );

        // [Rescan]
        boolean rescanHover = isInside(mouseX, mouseY, rescanX, rescanY, rescanW, FOOTER_HEIGHT);
        AutopsyIconRenderer.drawBeveledButton(
            guiGraphics,
            rescanX,
            rescanY,
            rescanW,
            FOOTER_HEIGHT,
            rescanHover,
            true
        );
        Component rescanText = Component.translatable(AutopsyLangKeys.UI_REPORT_RESCAN);
        int rescanContentW = 16 + 3 + font.width(rescanText);
        int rescanStartX = rescanX + Math.max(3, (rescanW - rescanContentW) / 2);
        AutopsyIconRenderer.drawIcon(guiGraphics, AutopsyIconSpec.BTN_SCAN, rescanStartX, rescanY + 2);
        guiGraphics.drawString(
            font,
            clipText(font, rescanText.getString(), Math.max(12, rescanW - 23)),
            rescanStartX + 19,
            rescanY + 6,
            AutopsyIconRenderer.COLOR_TEXT_DARK,
            false
        );
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!open) {
            return false;
        }
        recomputeLayout();

        // Clicking outside the card dismisses it and consumes the click so background buttons
        // (such as AE2's Cancel Crafting button) cannot be accidentally pressed.
        if (!isInside(mouseX, mouseY, cardX, cardY, cardW, cardH)) {
            if (button == 0 || button == 1) {
                playClickSound();
                close();
            }
            return true;
        }

        if (button != 0) {
            return true;
        }

        // Close button
        if (isInside(mouseX, mouseY, closeBtnX, closeBtnY, CLOSE_BTN_SIZE, CLOSE_BTN_SIZE)) {
            playClickSound();
            close();
            return true;
        }

        // [Locate All]
        boolean hasFindings = !loading && report != null && !report.isEmpty();
        if (hasFindings && isInside(mouseX, mouseY, locateAllX, locateAllY, locateAllW, FOOTER_HEIGHT)) {
            playClickSound();
            AutopsyBridges.waypoints().focusAll(report.findings());
            closeAndExitScreen();
            return true;
        }

        // [Rescan]
        if (isInside(mouseX, mouseY, rescanX, rescanY, rescanW, FOOTER_HEIGHT)) {
            playClickSound();
            if (screen instanceof AutopsyCraftingScreenHook hook) {
                markLoading();
                hook.appliedautopsy$triggerDiagnose(currentTargetKeyId, true);
            }
            return true;
        }

        // Scrollbar click / drag start
        int trackX = listX + listW - SCROLLBAR_WIDTH - 1;
        int trackY = listY + 1;
        int trackH = listH - 2;
        int maxScroll = getMaxScrollPx();
        if (maxScroll > 0 && isInside(mouseX, mouseY, trackX, trackY, SCROLLBAR_WIDTH, trackH)) {
            draggingScrollbar = true;
            dragStartMouseY = mouseY;
            dragStartOffsetPx = scrollOffsetPx;
            return true;
        }

        // Row [Locate] button hit-test
        if (hasFindings && isInside(mouseX, mouseY, listX + 1, listY + 1, contentW, listH - 2)) {
            List<ProviderTargetFinding> findings = report.findings();
            int startY = listY + 1 - scrollOffsetPx;
            for (int i = 0; i < findings.size(); i++) {
                int rowY = startY + i * ROW_HEIGHT;
                int locBtnX = listX + 1 + contentW - LOCATE_BTN_SIZE - 3;
                int locBtnY = rowY + (ROW_HEIGHT - LOCATE_BTN_SIZE) / 2;
                if (isInside(mouseX, mouseY, locBtnX, locBtnY, LOCATE_BTN_SIZE, LOCATE_BTN_SIZE)) {
                    playClickSound();
                    AutopsyBridges.waypoints().focusTarget(findings.get(i));
                    closeAndExitScreen();
                    return true;
                }
            }
        }

        return true;
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button) {
        if (!open) {
            return false;
        }
        if (draggingScrollbar && button == 0) {
            int maxScroll = getMaxScrollPx();
            if (maxScroll > 0) {
                int trackH = listH - 2;
                int totalContentH = getTotalContentHeightPx();
                int thumbH = Math.max(16, (int) Math.round((double) trackH * trackH / totalContentH));
                int travel = Math.max(1, trackH - thumbH);
                double deltaY = mouseY - dragStartMouseY;
                int nextOffset = dragStartOffsetPx + (int) Math.round(deltaY * maxScroll / travel);
                scrollOffsetPx = clampScroll(nextOffset);
            }
            return true;
        }
        return true;
    }

    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (!open) {
            return false;
        }
        if (button == 0) {
            draggingScrollbar = false;
        }
        return true;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        if (!open) {
            return false;
        }
        recomputeLayout();
        if (scrollY != 0.0 && getMaxScrollPx() > 0) {
            int delta = scrollY > 0.0 ? -WHEEL_STEP_PX : WHEEL_STEP_PX;
            scrollOffsetPx = clampScroll(scrollOffsetPx + delta);
        }
        // Always consume wheel while open so AE2's background table does not scroll behind the card
        return true;
    }

    private void recomputeLayout() {
        int screenW = screen.width;
        int screenH = screen.height;
        int guiLeft = screen.getGuiLeft();
        int guiTop = screen.getGuiTop();
        int guiW = screen.getXSize();
        int guiH = screen.getYSize();

        this.cardW = Math.min(TARGET_WIDTH, Math.max(180, screenW - 16));
        this.cardH = Math.min(TARGET_HEIGHT, Math.max(140, screenH - 16));

        int desiredX = guiLeft + (guiW - cardW) / 2;
        // Strict right-edge clamp: never cross CraftingCPUScreen's right edge into JEI/EMI!
        int maxRightEdge = Math.min(screenW - 4, guiLeft + guiW);
        if (desiredX + cardW > maxRightEdge) {
            desiredX = maxRightEdge - cardW;
        }
        this.cardX = Math.max(4, desiredX);

        int desiredY = guiTop + (guiH - cardH) / 2;
        this.cardY = Math.max(4, Math.min(desiredY, screenH - cardH - 4));

        this.closeBtnX = cardX + cardW - PAD - CLOSE_BTN_SIZE;
        this.closeBtnY = cardY + PAD + 1;

        this.summaryX = cardX + PAD;
        this.summaryY = cardY + PAD + HEADER_HEIGHT + 2;
        this.summaryW = cardW - PAD * 2;

        this.listX = cardX + PAD;
        this.listY = summaryY + SUMMARY_HEIGHT + 3;
        this.listW = cardW - PAD * 2;
        int footerTop = cardY + cardH - PAD - FOOTER_HEIGHT;
        this.listH = Math.max(ROW_HEIGHT + 2, footerTop - 4 - listY);
        this.contentW = listW - 2 - SCROLLBAR_WIDTH;

        int footerGap = 6;
        int halfBtnW = (cardW - PAD * 2 - footerGap) / 2;
        this.locateAllX = cardX + PAD;
        this.locateAllY = footerTop;
        this.locateAllW = halfBtnW;
        this.rescanX = locateAllX + locateAllW + footerGap;
        this.rescanY = footerTop;
        this.rescanW = (cardX + cardW - PAD) - rescanX;
    }

    private Component resolveHeaderTitle() {
        if (report != null && !report.targetDisplayName().isBlank()) {
            return Component.literal(report.targetDisplayName());
        }
        return Component.translatable(AutopsyLangKeys.UI_REPORT_TITLE);
    }

    private Component resolveHeaderSubtitle() {
        if (loading) {
            return Component.translatable(AutopsyLangKeys.UI_REPORT_LOADING);
        }
        if (report == null) {
            return Component.translatable(AutopsyLangKeys.UI_REPORT_TITLE);
        }
        MutableComponent sub = Component.empty();
        if (report.requestedAmount() > 0L) {
            sub.append(Component.translatable(
                AutopsyLangKeys.UI_REPORT_TARGET_PROGRESS,
                report.craftedAmount(),
                report.requestedAmount()
            ));
        } else {
            sub.append(Component.translatable(report.overallSeverity().langKey()));
        }
        if (report.fromCache()) {
            sub.append(" · ").append(Component.translatable(AutopsyLangKeys.UI_REPORT_CACHED));
        }
        return sub;
    }

    private List<Component> buildRowTooltip(
        ProviderTargetFinding finding,
        Component titleComp,
        Component detailComp,
        Component coordsComp
    ) {
        List<Component> lines = new ArrayList<>(6);
        lines.add(titleComp.copy().withStyle(style -> style.withColor(finding.severity().rgb())));
        lines.add(
            Component.translatable(finding.severity().langKey())
                .append(" · ")
                .append(Component.translatable(finding.phase().langKey()))
                .withStyle(ChatFormatting.GRAY)
        );
        lines.add(detailComp.copy().withStyle(ChatFormatting.WHITE));
        if (!finding.targetBlockName().isBlank()) {
            lines.add(Component.literal(finding.targetBlockName()).withStyle(ChatFormatting.DARK_GRAY));
        } else {
            lines.add(Component.translatable(AutopsyLangKeys.UI_REPORT_NO_TARGET).withStyle(ChatFormatting.DARK_GRAY));
        }
        lines.add(
            coordsComp.copy()
                .append(" (")
                .append(finding.dimensionId().toString())
                .append(")")
                .withStyle(ChatFormatting.GRAY)
        );
        return lines;
    }

    private void closeAndExitScreen() {
        close();
        Minecraft.getInstance().setScreen(null);
    }

    private int getTotalContentHeightPx() {
        if (report == null) {
            return 0;
        }
        return report.findings().size() * ROW_HEIGHT;
    }

    private int getMaxScrollPx() {
        int viewportH = Math.max(0, listH - 2);
        return Math.max(0, getTotalContentHeightPx() - viewportH);
    }

    private int clampScroll(int px) {
        return Math.max(0, Math.min(px, getMaxScrollPx()));
    }

    private static Component translateWithArgs(String key, List<String> args) {
        if (args == null || args.isEmpty()) {
            return Component.translatable(key);
        }
        return Component.translatable(key, args.toArray(Object[]::new));
    }

    private static String shortenBlockName(String raw) {
        int colon = raw.indexOf(':');
        return colon >= 0 && colon + 1 < raw.length() ? raw.substring(colon + 1) : raw;
    }

    private static String clipText(Font font, String text, int maxWidth) {
        if (maxWidth <= 0 || text.isEmpty()) {
            return "";
        }
        if (font.width(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "...";
        int ellipsisW = font.width(ellipsis);
        if (maxWidth <= ellipsisW) {
            return font.plainSubstrByWidth(text, maxWidth);
        }
        return font.plainSubstrByWidth(text, maxWidth - ellipsisW) + ellipsis;
    }

    private static void drawPixelCross(GuiGraphics guiGraphics, int x, int y, int argb) {
        for (int i = 0; i < 6; i++) {
            guiGraphics.fill(x + i, y + i, x + i + 1, y + i + 1, argb);
            guiGraphics.fill(x + (5 - i), y + i, x + (6 - i), y + i + 1, argb);
        }
    }

    private static boolean isInside(double px, double py, int x, int y, int w, int h) {
        return px >= x && px < x + w && py >= y && py < y + h;
    }

    private static void playClickSound() {
        Minecraft.getInstance().getSoundManager()
            .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }
}
