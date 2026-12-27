package com.oritong.appliedautopsy.mixin.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.me.crafting.CraftingCPUScreen;
import appeng.client.gui.me.crafting.CraftingStatusTableRenderer;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.Scrollbar;
import appeng.menu.me.crafting.CraftingCPUMenu;
import appeng.menu.me.crafting.CraftingStatus;
import appeng.menu.me.crafting.CraftingStatusEntry;
import appeng.menu.me.crafting.CraftingStatusMenu;
import com.oritong.appliedautopsy.api.AutopsyConfig;
import com.oritong.appliedautopsy.client.ui.AutopsyClientUi;
import com.oritong.appliedautopsy.client.ui.AutopsyCraftingScreenHook;
import com.oritong.appliedautopsy.client.ui.AutopsyReportOverlay;
import com.oritong.appliedautopsy.client.ui.AutopsyScanButton;
import com.oritong.appliedautopsy.client.ui.AutopsyTableLayoutHook;
import com.oritong.appliedautopsy.client.ui.StagnationTracker;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Pure client-side integration into AE2's {@link CraftingCPUScreen} (and subclasses such as
 * {@code CraftingStatusScreen}): injects the 16x16 left-toolbar scan button, tracks crafting
 * entry stagnation every second, and hosts the floating autopsy report card.
 */
@Mixin(value = CraftingCPUScreen.class, remap = false)
public abstract class CraftingCPUScreenMixin<T extends CraftingCPUMenu>
    extends AEBaseScreen<T>
    implements AutopsyCraftingScreenHook {

    @Shadow
    @Final
    private CraftingStatusTableRenderer table;

    @Shadow
    @Final
    private Scrollbar scrollbar;

    @Shadow
    private CraftingStatus status;

    @Shadow
    private List<CraftingStatusEntry> getVisualEntries() {
        throw new AssertionError();
    }

    @Unique
    private StagnationTracker appliedautopsy$tracker;

    @Unique
    private AutopsyReportOverlay appliedautopsy$overlay;

    @Unique
    private AutopsyScanButton appliedautopsy$scanButton;

    @Unique
    private int appliedautopsy$lastSelectedCpuSerial = Integer.MIN_VALUE;

    protected CraftingCPUScreenMixin(T menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
    }

    @Inject(
        method = "<init>(Lappeng/menu/me/crafting/CraftingCPUMenu;Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/network/chat/Component;Lappeng/client/gui/style/ScreenStyle;)V",
        at = @At("TAIL")
    )
    private void appliedautopsy$onInit(
        T menu,
        Inventory playerInventory,
        Component title,
        ScreenStyle style,
        CallbackInfo ci
    ) {
        AutopsyClientUi.register();
        this.appliedautopsy$tracker = new StagnationTracker();
        this.appliedautopsy$overlay = new AutopsyReportOverlay((CraftingCPUScreen<?>) (Object) this);
        this.appliedautopsy$scanButton = new AutopsyScanButton(btn -> this.appliedautopsy$triggerDiagnose("", false));
        this.addToLeftToolbar(this.appliedautopsy$scanButton);
    }

    @Inject(method = "postUpdate(Lappeng/menu/me/crafting/CraftingStatus;)V", at = @At("HEAD"))
    private void appliedautopsy$onPostUpdateHead(CraftingStatus incoming, CallbackInfo ci) {
        if (incoming != null && incoming.isFullStatus() && this.appliedautopsy$tracker != null) {
            this.appliedautopsy$tracker.onFullStatusIncoming(appliedautopsy$currentCpuSerial());
        }
    }

    @Inject(method = "postUpdate(Lappeng/menu/me/crafting/CraftingStatus;)V", at = @At("TAIL"))
    private void appliedautopsy$onPostUpdateTail(CraftingStatus incoming, CallbackInfo ci) {
        if (this.appliedautopsy$tracker != null) {
            this.appliedautopsy$tracker.tick(this.status, appliedautopsy$currentCpuSerial());
        }
    }

    @Inject(method = "updateBeforeRender()V", at = @At("TAIL"))
    private void appliedautopsy$onUpdateBeforeRender(CallbackInfo ci) {
        if (this.appliedautopsy$tracker == null) {
            return;
        }
        int serial = appliedautopsy$currentCpuSerial();
        if (serial != this.appliedautopsy$lastSelectedCpuSerial) {
            if (this.appliedautopsy$lastSelectedCpuSerial != Integer.MIN_VALUE) {
                this.appliedautopsy$tracker.reset();
                if (this.appliedautopsy$overlay != null) {
                    this.appliedautopsy$overlay.reset();
                }
            }
            this.appliedautopsy$lastSelectedCpuSerial = serial;
        }

        this.appliedautopsy$tracker.tick(this.status, serial);

        if (this.appliedautopsy$scanButton != null) {
            boolean hasActiveJob = !this.getVisualEntries().isEmpty();
            this.appliedautopsy$scanButton.active = hasActiveJob || AutopsyConfig.enableMockClientData();
        }
    }

    @Override
    public StagnationTracker appliedautopsy$getTracker() {
        return this.appliedautopsy$tracker;
    }

    @Override
    public AutopsyReportOverlay appliedautopsy$getOverlay() {
        return this.appliedautopsy$overlay;
    }

    @Override
    public void appliedautopsy$triggerDiagnose(String targetKeyId, boolean forceRefresh) {
        String normalized = targetKeyId != null ? targetKeyId : "";
        if (!this.appliedautopsy$overlay.isOpen()) {
            this.appliedautopsy$overlay.openLoading(normalized);
        } else {
            this.appliedautopsy$overlay.markLoading();
        }
        AutopsyClientUi.requestDiagnose(this.menu.containerId, normalized, forceRefresh);
    }

    @Override
    @Nullable
    public CraftingStatusEntry appliedautopsy$findEntryAt(double mouseX, double mouseY) {
        if (this.status == null || this.table == null) {
            return null;
        }
        List<CraftingStatusEntry> entries = this.getVisualEntries();
        if (entries.isEmpty()) {
            return null;
        }

        int localX = (int) Math.floor(mouseX) - this.getGuiLeft();
        int localY = (int) Math.floor(mouseY) - this.getGuiTop();

        AutopsyTableLayoutHook layout = (AutopsyTableLayoutHook) (Object) this.table;
        int tableX = layout.appliedautopsy$getTableX();
        int tableY = layout.appliedautopsy$getTableY();
        int rows = layout.appliedautopsy$getTableRows();
        int scroll = this.scrollbar != null ? this.scrollbar.getCurrentScroll() : 0;

        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < 3; col++) {
                int idx = (row + scroll) * 3 + col;
                if (idx < 0 || idx >= entries.size()) {
                    break;
                }
                int cellX = tableX + col * 68;
                int cellY = tableY + row * 23;
                if (localX >= cellX && localX <= cellX + 67 && localY >= cellY && localY <= cellY + 22) {
                    return entries.get(idx);
                }
            }
        }
        return null;
    }

    @Unique
    private int appliedautopsy$currentCpuSerial() {
        if (this.menu instanceof CraftingStatusMenu statusMenu) {
            return statusMenu.getSelectedCpuSerial();
        }
        return this.menu.containerId;
    }
}
