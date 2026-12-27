package com.oritong.appliedautopsy.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Platform isolation boundary for all NeoForge {@code BlockCapability} queries.
 * Backporting to 1.20.1 Forge only requires swapping this class.
 *
 * <p>Every query guards against unloaded chunks with {@link ServerLevel#isLoaded(BlockPos)}
 * so diagnostics never force-load chunks.
 */
public final class CapabilityBridge {
    private static final String[] PASSIVE_KEYWORDS = {
        "chest", "barrel", "hopper", "crate", "drawer", "buffer", "storage", "bin", "shulker"
    };

    private CapabilityBridge() {
    }

    public record EnergyProbe(
        boolean present,
        int stored,
        int maxStored,
        boolean canReceive,
        boolean canExtract
    ) {
        public static final EnergyProbe ABSENT = new EnergyProbe(false, 0, 0, false, false);

        public boolean isEmpty() {
            return present && stored <= 0;
        }
    }

    public record InventoryProbe(
        boolean present,
        int slots,
        int occupiedSlots,
        int fullSlots,
        int totalItems,
        boolean hasFreeSpace
    ) {
        public static final InventoryProbe ABSENT = new InventoryProbe(false, 0, 0, 0, 0, false);

        public boolean isEmpty() {
            return present && totalItems <= 0;
        }

        public boolean isFull() {
            return present && slots > 0 && !hasFreeSpace;
        }
    }

    public record FluidProbe(
        boolean present,
        int tanks,
        long totalFluidMb,
        long totalCapacityMb,
        boolean hasFreeSpace
    ) {
        public static final FluidProbe ABSENT = new FluidProbe(false, 0, 0L, 0L, false);

        public boolean isEmpty() {
            return present && totalFluidMb <= 0L;
        }

        public boolean isFull() {
            return present && tanks > 0 && totalCapacityMb > 0L && !hasFreeSpace;
        }
    }

    public static EnergyProbe probeEnergy(ServerLevel level, BlockPos pos, @Nullable Direction side) {
        if (!isLoadedSafe(level, pos)) {
            return EnergyProbe.ABSENT;
        }
        IEnergyStorage storage = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, side);
        if (storage == null && side != null) {
            storage = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, null);
        }
        if (storage == null) {
            return EnergyProbe.ABSENT;
        }
        return new EnergyProbe(
            true,
            Math.max(0, storage.getEnergyStored()),
            Math.max(0, storage.getMaxEnergyStored()),
            storage.canReceive(),
            storage.canExtract()
        );
    }

    public static InventoryProbe probeInventory(ServerLevel level, BlockPos pos, @Nullable Direction side) {
        if (!isLoadedSafe(level, pos)) {
            return InventoryProbe.ABSENT;
        }
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
        if (handler == null && side != null) {
            handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        }
        if (handler == null) {
            return InventoryProbe.ABSENT;
        }
        int slots = Math.max(0, handler.getSlots());
        int occupied = 0;
        int full = 0;
        int totalItems = 0;
        boolean hasFreeSpace = false;
        for (int i = 0; i < slots; i++) {
            var stack = handler.getStackInSlot(i);
            int limit = Math.max(0, handler.getSlotLimit(i));
            if (stack.isEmpty()) {
                hasFreeSpace = true;
            } else {
                occupied++;
                int count = stack.getCount();
                totalItems += count;
                int maxCount = Math.min(limit > 0 ? limit : stack.getMaxStackSize(), stack.getMaxStackSize());
                if (count >= maxCount) {
                    full++;
                } else {
                    hasFreeSpace = true;
                }
            }
        }
        return new InventoryProbe(true, slots, occupied, full, totalItems, hasFreeSpace);
    }

    public static FluidProbe probeFluid(ServerLevel level, BlockPos pos, @Nullable Direction side) {
        if (!isLoadedSafe(level, pos)) {
            return FluidProbe.ABSENT;
        }
        IFluidHandler handler = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, side);
        if (handler == null && side != null) {
            handler = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null);
        }
        if (handler == null) {
            return FluidProbe.ABSENT;
        }
        int tanks = Math.max(0, handler.getTanks());
        long totalFluid = 0L;
        long totalCapacity = 0L;
        boolean hasFreeSpace = false;
        for (int i = 0; i < tanks; i++) {
            int capacity = Math.max(0, handler.getTankCapacity(i));
            int amount = Math.max(0, handler.getFluidInTank(i).getAmount());
            totalFluid += amount;
            totalCapacity += capacity;
            if (amount < capacity) {
                hasFreeSpace = true;
            }
        }
        return new FluidProbe(true, tanks, totalFluid, totalCapacity, hasFreeSpace);
    }

    public static boolean hasAnyTargetCapability(ServerLevel level, BlockPos pos, @Nullable Direction side) {
        return probeInventory(level, pos, side).present()
            || probeFluid(level, pos, side).present()
            || probeEnergy(level, pos, side).present();
    }

    /**
     * Heuristic check for P1 passive buffer detection: returns true if the loaded block
     * exposes an item handler, does NOT expose energy storage, and appears to be a passive
     * storage container (vanilla container BE or storage-like block id).
     */
    public static boolean isPassiveStorageCandidate(ServerLevel level, BlockPos pos, @Nullable Direction side) {
        if (!isLoadedSafe(level, pos)) {
            return false;
        }
        if (probeEnergy(level, pos, side).present()) {
            return false;
        }
        if (!probeInventory(level, pos, side).present()) {
            return false;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof BaseContainerBlockEntity) {
            return true;
        }
        ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock());
        if (blockId == null) {
            return false;
        }
        String path = blockId.getPath().toLowerCase(Locale.ROOT);
        for (String keyword : PASSIVE_KEYWORDS) {
            if (path.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isLoadedSafe(@Nullable ServerLevel level, @Nullable BlockPos pos) {
        return level != null && pos != null && level.isLoaded(pos);
    }
}
