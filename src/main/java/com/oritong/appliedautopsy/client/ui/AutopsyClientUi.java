package com.oritong.appliedautopsy.client.ui;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.me.crafting.CraftingCPUScreen;
import appeng.menu.me.crafting.CraftingStatusEntry;
import com.oritong.appliedautopsy.AppliedAutopsy;
import com.oritong.appliedautopsy.api.AutopsyBridges;
import com.oritong.appliedautopsy.api.AutopsyConfig;
import com.oritong.appliedautopsy.api.AutopsyLangKeys;
import com.oritong.appliedautopsy.api.AutopsyReport;
import com.oritong.appliedautopsy.api.DiagnoseRequest;
import com.oritong.appliedautopsy.network.AutopsyNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Visual-2D client bootstrap and screen-event coordinator.
 *
 * <p>Wires {@link AutopsyBridges#setClientReportReceiver} and handles floating report-card
 * input priority (ESC-first dismissal, mouse capture, Shift+Left-Click targeted diagnosis,
 * and clean screen-close state resets).
 */
@EventBusSubscriber(modid = AppliedAutopsy.MOD_ID, value = Dist.CLIENT)
public final class AutopsyClientUi {
    private static final AtomicBoolean REGISTERED = new AtomicBoolean(false);

    private AutopsyClientUi() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(AutopsyClientUi::register);
    }

    /**
     * Idempotently registers Visual-2D's report receiver bridge and screen event listeners.
     */
    public static void register() {
        if (!REGISTERED.compareAndSet(false, true)) {
            return;
        }
        AutopsyBridges.setClientReportReceiver(AutopsyClientUi::onReportReceived);
        NeoForge.EVENT_BUS.addListener(AutopsyClientUi::onKeyPressedPre);
        NeoForge.EVENT_BUS.addListener(AutopsyClientUi::onMouseClickedPre);
        NeoForge.EVENT_BUS.addListener(AutopsyClientUi::onMouseDraggedPre);
        NeoForge.EVENT_BUS.addListener(AutopsyClientUi::onMouseReleasedPre);
        NeoForge.EVENT_BUS.addListener(AutopsyClientUi::onMouseScrolledPre);
        NeoForge.EVENT_BUS.addListener(AutopsyClientUi::onScreenRenderPost);
        NeoForge.EVENT_BUS.addListener(AutopsyClientUi::onScreenClosing);
    }

    public static void onReportReceived(@Nullable AutopsyReport report) {
        if (report == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        Screen screen = mc.screen;
        if (screen instanceof CraftingCPUScreen<?> && screen instanceof AutopsyCraftingScreenHook hook) {
            hook.appliedautopsy$getTracker().recordReport(report);
            hook.appliedautopsy$getOverlay().onReportReceived(report);
        }
    }

    public static boolean isOverlayOpenFor(@Nullable AEBaseScreen<?> screen) {
        if (screen instanceof AutopsyCraftingScreenHook hook) {
            return hook.appliedautopsy$getOverlay().isOpen();
        }
        return false;
    }

    /**
     * Dispatches a diagnostic request to the server (or mock data provider when enabled).
     */
    public static void requestDiagnose(int containerId, String targetKeyId, boolean forceRefresh) {
        Minecraft mc = Minecraft.getInstance();
        BlockPos mockAnchor = mc.player != null ? mc.player.blockPosition() : null;
        ResourceLocation mockDim = mc.level != null ? mc.level.dimension().location() : null;
        AutopsyNetwork.requestDiagnose(
            new DiagnoseRequest(containerId, targetKeyId != null ? targetKeyId : "", forceRefresh),
            mockAnchor,
            mockDim
        );
    }

    /**
     * Appends concise stagnation diagnostic lines to AE2's native crafting slot tooltip.
     */
    public static List<Component> appendStagnantTooltip(
        @Nullable AEBaseScreen<?> screen,
        @Nullable CraftingStatusEntry entry,
        List<Component> baseTooltip
    ) {
        if (!(screen instanceof AutopsyCraftingScreenHook hook) || entry == null) {
            return baseTooltip;
        }
        StagnationTracker.StagnantInfo info = hook.appliedautopsy$getTracker().getStagnantInfo(entry);
        if (info == null) {
            return baseTooltip;
        }

        List<Component> result = baseTooltip instanceof ArrayList<Component>
            ? baseTooltip
            : new ArrayList<>(baseTooltip);
        result.add(
            Component.translatable(AutopsyLangKeys.TOOLTIP_STAGNANT_HEADER)
                .withStyle(style -> style.withColor(info.severity().rgb()))
        );
        result.add(
            Component.translatable(AutopsyLangKeys.TOOLTIP_STAGNANT_DURATION, info.stagnantSeconds())
                .withStyle(ChatFormatting.GRAY)
        );
        result.add(
            Component.translatable(AutopsyLangKeys.TOOLTIP_STAGNANT_HINT)
                .withStyle(style -> style.withColor(0xB688F2))
        );
        return result;
    }

    private static void onKeyPressedPre(ScreenEvent.KeyPressed.Pre event) {
        if (!(event.getScreen() instanceof AutopsyCraftingScreenHook hook)) {
            return;
        }
        AutopsyReportOverlay overlay = hook.appliedautopsy$getOverlay();
        if (!overlay.isOpen()) {
            return;
        }
        if (event.getKeyCode() == GLFW.GLFW_KEY_ESCAPE) {
            overlay.close();
            event.setCanceled(true);
        }
    }

    private static void onMouseClickedPre(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!(event.getScreen() instanceof AutopsyCraftingScreenHook hook)) {
            return;
        }
        AutopsyReportOverlay overlay = hook.appliedautopsy$getOverlay();
        if (overlay.isOpen()) {
            if (overlay.mouseClicked(event.getMouseX(), event.getMouseY(), event.getButton())) {
                event.setCanceled(true);
            }
            return;
        }

        // Shift + Left-Click on a stagnant crafting slot opens targeted diagnosis
        if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_LEFT && Screen.hasShiftDown()) {
            CraftingStatusEntry entry = hook.appliedautopsy$findEntryAt(event.getMouseX(), event.getMouseY());
            if (entry != null && entry.getWhat() != null) {
                boolean stagnant = hook.appliedautopsy$getTracker().isStagnant(entry);
                boolean mockActive = AutopsyConfig.enableMockClientData()
                    && (entry.getActiveAmount() + entry.getPendingAmount() > 0L);
                if (stagnant || mockActive) {
                    String targetKeyId = StagnationTracker.serializeKey(entry.getWhat());
                    hook.appliedautopsy$triggerDiagnose(targetKeyId, false);
                    event.setCanceled(true);
                }
            }
        }
    }

    private static void onMouseDraggedPre(ScreenEvent.MouseDragged.Pre event) {
        if (!(event.getScreen() instanceof AutopsyCraftingScreenHook hook)) {
            return;
        }
        AutopsyReportOverlay overlay = hook.appliedautopsy$getOverlay();
        if (overlay.isOpen() && overlay.mouseDragged(event.getMouseX(), event.getMouseY(), event.getMouseButton())) {
            event.setCanceled(true);
        }
    }

    private static void onMouseReleasedPre(ScreenEvent.MouseButtonReleased.Pre event) {
        if (!(event.getScreen() instanceof AutopsyCraftingScreenHook hook)) {
            return;
        }
        AutopsyReportOverlay overlay = hook.appliedautopsy$getOverlay();
        if (overlay.isOpen() && overlay.mouseReleased(event.getMouseX(), event.getMouseY(), event.getButton())) {
            event.setCanceled(true);
        }
    }

    private static void onMouseScrolledPre(ScreenEvent.MouseScrolled.Pre event) {
        if (!(event.getScreen() instanceof AutopsyCraftingScreenHook hook)) {
            return;
        }
        AutopsyReportOverlay overlay = hook.appliedautopsy$getOverlay();
        if (overlay.isOpen()
            && overlay.mouseScrolled(event.getMouseX(), event.getMouseY(), event.getScrollDeltaY())) {
            event.setCanceled(true);
        }
    }

    private static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof AutopsyCraftingScreenHook hook)) {
            return;
        }
        AutopsyReportOverlay overlay = hook.appliedautopsy$getOverlay();
        if (overlay.isOpen()) {
            overlay.render(event.getGuiGraphics(), event.getMouseX(), event.getMouseY(), event.getPartialTick());
        }
    }

    private static void onScreenClosing(ScreenEvent.Closing event) {
        if (event.getScreen() instanceof AutopsyCraftingScreenHook hook) {
            hook.appliedautopsy$getTracker().reset();
            hook.appliedautopsy$getOverlay().reset();
        }
    }
}
