package com.oritong.appliedautopsy.compat;

import com.oritong.appliedautopsy.api.AutopsyCause;
import com.oritong.appliedautopsy.api.AutopsyPhase;
import com.oritong.appliedautopsy.api.AutopsySeverity;
import com.oritong.appliedautopsy.api.IMachineDiagnosticAdapter;
import com.oritong.appliedautopsy.api.ProviderTargetFinding;
import com.oritong.appliedautopsy.platform.CapabilityBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Soft-dependency isolated read-only adapter for Mekanism machines.
 *
 * <p>Contains ZERO compile-time references to {@code mekanism.*}; all lookups use
 * cached reflection guarded by {@link ModList#isLoaded(String)} and concrete package prefix
 * checks so the absence of Mekanism can never trigger {@link ClassNotFoundException} or
 * {@link NoClassDefFoundError}.
 */
public final class MekanismAdapter implements IMachineDiagnosticAdapter {
    public static final String ID = "mekanism";
    private static final String MOD_ID = "mekanism";
    private static final String MEK_PACKAGE_PREFIX = "mekanism.";
    private static final Method NO_METHOD = findSentinel();

    private final Map<Class<?>, BeReflection> beCache = new ConcurrentHashMap<>();
    private final Map<MethodKey, Method> methodCache = new ConcurrentHashMap<>();

    @Override
    public String id() {
        return ID;
    }

    @Override
    public boolean isAvailable() {
        try {
            ModList modList = ModList.get();
            return modList != null && modList.isLoaded(MOD_ID);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public Optional<ProviderTargetFinding> inspect(
        ServerLevel level,
        BlockPos providerPos,
        @Nullable Direction providerFace,
        BlockPos targetPos,
        @Nullable Direction targetSide,
        AutopsyPhase phase
    ) {
        if (!isAvailable() || level == null || targetPos == null || !level.isLoaded(targetPos)) {
            return Optional.empty();
        }
        BlockEntity be = level.getBlockEntity(targetPos);
        if (be == null || !be.getClass().getName().startsWith(MEK_PACKAGE_PREFIX)) {
            return Optional.empty();
        }

        BeReflection ref = beCache.computeIfAbsent(be.getClass(), MekanismAdapter::resolveBeReflection);
        ResourceLocation dim = level.dimension().location();
        String blockName = resolveBlockId(level, targetPos);
        AutopsyPhase effectivePhase = phase != null ? phase : AutopsyPhase.RETURN_PENDING;

        // 1. Multiblock structure not formed
        Optional<ProviderTargetFinding> multiblockIssue = checkMultiblock(
            be, ref, dim, providerPos, providerFace, targetPos, blockName, effectivePhase
        );
        if (multiblockIssue.isPresent()) {
            return multiblockIssue;
        }

        // 2. Redstone control disabled
        Optional<ProviderTargetFinding> redstoneIssue = checkRedstoneControl(
            be, ref, dim, providerPos, providerFace, targetPos, blockName
        );
        if (redstoneIssue.isPresent()) {
            return redstoneIssue;
        }

        // 3. Energy depleted (Mekanism energy container first, CapabilityBridge fallback)
        Optional<ProviderTargetFinding> energyIssue = checkEnergy(
            level, be, ref, dim, providerPos, providerFace, targetPos, targetSide, blockName, effectivePhase
        );
        if (energyIssue.isPresent()) {
            return energyIssue;
        }

        // 4. Side config / auto-eject / output full
        Optional<ProviderTargetFinding> ioIssue = checkSideConfigAndOutputs(
            level, be, ref, dim, providerPos, providerFace, targetPos, targetSide, blockName, effectivePhase
        );
        if (ioIssue.isPresent()) {
            return ioIssue;
        }

        // 5. Recipe mismatch / stalled processing despite inputs & power
        return checkRecipeState(
            level, be, ref, dim, providerPos, providerFace, targetPos, targetSide, blockName, effectivePhase
        );
    }

    private Optional<ProviderTargetFinding> checkMultiblock(
        BlockEntity be,
        BeReflection ref,
        ResourceLocation dim,
        BlockPos providerPos,
        @Nullable Direction providerFace,
        BlockPos targetPos,
        String blockName,
        AutopsyPhase phase
    ) {
        if (ref.getMultiblock == NO_METHOD) {
            return Optional.empty();
        }
        Object multiblock = invokeNoArg(ref.getMultiblock, be);
        if (multiblock == null) {
            return Optional.empty();
        }
        Method isFormed = findCachedMethod(multiblock.getClass(), "isFormed");
        if (isFormed == NO_METHOD) {
            return Optional.empty();
        }
        Object formed = invokeNoArg(isFormed, multiblock);
        if (Boolean.FALSE.equals(formed)) {
            return Optional.of(makeFinding(
                AutopsyCause.STRUCTURE_INVALID,
                AutopsySeverity.ERROR,
                phase,
                dim,
                providerPos,
                providerFace,
                targetPos,
                blockName,
                List.of(blockName)
            ));
        }
        return Optional.empty();
    }

    private Optional<ProviderTargetFinding> checkRedstoneControl(
        BlockEntity be,
        BeReflection ref,
        ResourceLocation dim,
        BlockPos providerPos,
        @Nullable Direction providerFace,
        BlockPos targetPos,
        String blockName
    ) {
        if (ref.canFunction != NO_METHOD) {
            Object canFunc = invokeNoArg(ref.canFunction, be);
            if (Boolean.FALSE.equals(canFunc)) {
                String mode = "REDSTONE";
                if (ref.getControlType != NO_METHOD) {
                    Object ctrl = invokeNoArg(ref.getControlType, be);
                    if (ctrl != null) {
                        mode = ctrl.toString();
                    }
                }
                return Optional.of(makeFinding(
                    AutopsyCause.REDSTONE_LOCKED,
                    AutopsySeverity.WARNING,
                    AutopsyPhase.PUSH_FAILED,
                    dim,
                    providerPos,
                    providerFace,
                    targetPos,
                    blockName,
                    List.of(mode)
                ));
            }
        }
        return Optional.empty();
    }

    private Optional<ProviderTargetFinding> checkEnergy(
        ServerLevel level,
        BlockEntity be,
        BeReflection ref,
        ResourceLocation dim,
        BlockPos providerPos,
        @Nullable Direction providerFace,
        BlockPos targetPos,
        @Nullable Direction targetSide,
        String blockName,
        AutopsyPhase phase
    ) {
        if (ref.getEnergyContainer != NO_METHOD) {
            Object container = invokeNoArg(ref.getEnergyContainer, be);
            if (container != null) {
                double max = readEnergyValue(container, "getMaxEnergy");
                double stored = readEnergyValue(container, "getEnergy");
                boolean isEmpty = isContainerEmpty(container, stored);
                if (max > 0.0 && isEmpty) {
                    return Optional.of(makeFinding(
                        AutopsyCause.NO_POWER,
                        AutopsySeverity.ERROR,
                        phase,
                        dim,
                        providerPos,
                        providerFace,
                        targetPos,
                        blockName,
                        List.of(formatEnergy(stored), formatEnergy(max))
                    ));
                }
            }
        }

        CapabilityBridge.EnergyProbe probe = CapabilityBridge.probeEnergy(level, targetPos, targetSide);
        if (probe.present() && probe.isEmpty() && probe.maxStored() > 0) {
            return Optional.of(makeFinding(
                AutopsyCause.NO_POWER,
                AutopsySeverity.ERROR,
                phase,
                dim,
                providerPos,
                providerFace,
                targetPos,
                blockName,
                List.of(String.valueOf(probe.stored()), String.valueOf(probe.maxStored()))
            ));
        }
        return Optional.empty();
    }

    private Optional<ProviderTargetFinding> checkSideConfigAndOutputs(
        ServerLevel level,
        BlockEntity be,
        BeReflection ref,
        ResourceLocation dim,
        BlockPos providerPos,
        @Nullable Direction providerFace,
        BlockPos targetPos,
        @Nullable Direction targetSide,
        String blockName,
        AutopsyPhase phase
    ) {
        // Check Mekanism side configuration if available for the accessed face
        if (ref.getConfig != NO_METHOD && targetSide != null) {
            Object configComp = invokeNoArg(ref.getConfig, be);
            if (configComp != null) {
                String dataTypeName = querySideDataTypeName(configComp, targetSide);
                if (dataTypeName != null) {
                    String upper = dataTypeName.toUpperCase(Locale.ROOT);
                    if (upper.equals("NONE")) {
                        return Optional.of(makeFinding(
                            AutopsyCause.NO_RETURN_PATH,
                            AutopsySeverity.WARNING,
                            phase,
                            dim,
                            providerPos,
                            providerFace,
                            targetPos,
                            blockName,
                            List.of(blockName + " (" + targetSide.getName() + ")")
                        ));
                    }
                }
            }
        }

        // Check full inventory or fluid tanks via CapabilityBridge
        CapabilityBridge.InventoryProbe inv = CapabilityBridge.probeInventory(level, targetPos, targetSide);
        if (inv.isFull()) {
            return Optional.of(makeFinding(
                AutopsyCause.OUTPUT_FULL,
                AutopsySeverity.ERROR,
                phase,
                dim,
                providerPos,
                providerFace,
                targetPos,
                blockName,
                List.of(String.valueOf(inv.totalItems()))
            ));
        }

        CapabilityBridge.FluidProbe fluid = CapabilityBridge.probeFluid(level, targetPos, targetSide);
        if (fluid.isFull()) {
            return Optional.of(makeFinding(
                AutopsyCause.OUTPUT_FULL,
                AutopsySeverity.ERROR,
                phase,
                dim,
                providerPos,
                providerFace,
                targetPos,
                blockName,
                List.of(fluid.totalFluidMb() + "mB")
            ));
        }

        // Check auto-eject disabled while machine has items/fluids sitting inside
        if (ref.getEjector != NO_METHOD && (inv.present() && !inv.isEmpty() || fluid.present() && !fluid.isEmpty())) {
            Object ejector = invokeNoArg(ref.getEjector, be);
            if (ejector != null) {
                Method isEjecting = findCachedMethod(ejector.getClass(), "isEjecting");
                if (isEjecting != NO_METHOD && Boolean.FALSE.equals(invokeNoArg(isEjecting, ejector))) {
                    return Optional.of(makeFinding(
                        AutopsyCause.NO_RETURN_PATH,
                        AutopsySeverity.WARNING,
                        phase,
                        dim,
                        providerPos,
                        providerFace,
                        targetPos,
                        blockName,
                        List.of(blockName)
                    ));
                }
            }
        }

        return Optional.empty();
    }

    private Optional<ProviderTargetFinding> checkRecipeState(
        ServerLevel level,
        BlockEntity be,
        BeReflection ref,
        ResourceLocation dim,
        BlockPos providerPos,
        @Nullable Direction providerFace,
        BlockPos targetPos,
        @Nullable Direction targetSide,
        String blockName,
        AutopsyPhase phase
    ) {
        if (ref.getRecipeCacheLookupMonitor == NO_METHOD) {
            return Optional.empty();
        }
        boolean active = isMachineActive(be, ref);
        if (active) {
            return Optional.empty();
        }

        CapabilityBridge.InventoryProbe inv = CapabilityBridge.probeInventory(level, targetPos, targetSide);
        CapabilityBridge.FluidProbe fluid = CapabilityBridge.probeFluid(level, targetPos, targetSide);
        boolean hasInputs = (inv.present() && !inv.isEmpty()) || (fluid.present() && !fluid.isEmpty());
        if (!hasInputs) {
            return Optional.empty();
        }

        Object monitor = invokeNoArg(ref.getRecipeCacheLookupMonitor, be);
        if (monitor == null) {
            return Optional.empty();
        }
        Method hasNoRecipe = findCachedMethod(monitor.getClass(), "hasNoRecipe");
        if (hasNoRecipe != NO_METHOD && Boolean.TRUE.equals(invokeNoArg(hasNoRecipe, monitor))) {
            return Optional.of(makeFinding(
                AutopsyCause.RECIPE_MISMATCH,
                AutopsySeverity.ERROR,
                phase,
                dim,
                providerPos,
                providerFace,
                targetPos,
                blockName,
                List.of(blockName)
            ));
        }

        Method getCachedRecipe = findCachedMethod(monitor.getClass(), "getCachedRecipe", int.class);
        if (getCachedRecipe != NO_METHOD) {
            Object recipe = invokeSingleArg(getCachedRecipe, monitor, 0);
            if (recipe == null) {
                return Optional.of(makeFinding(
                    AutopsyCause.RECIPE_MISMATCH,
                    AutopsySeverity.ERROR,
                    phase,
                    dim,
                    providerPos,
                    providerFace,
                    targetPos,
                    blockName,
                    List.of(blockName)
                ));
            }
        }
        return Optional.empty();
    }

    private boolean isMachineActive(BlockEntity be, BeReflection ref) {
        if (ref.getActive != NO_METHOD) {
            Object active = invokeNoArg(ref.getActive, be);
            if (active instanceof Boolean b) {
                return b;
            }
        }
        if (ref.getOperatingTicks != NO_METHOD) {
            Object ticks = invokeNoArg(ref.getOperatingTicks, be);
            if (ticks instanceof Number n && n.intValue() > 0) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    private String querySideDataTypeName(Object configComp, Direction side) {
        try {
            Method getDataType = findCachedMethod(configComp.getClass(), "getDataType", findTransmissionItemClass(), Direction.class);
            if (getDataType != NO_METHOD) {
                Object transmissionItem = getEnumConstant(getDataType.getParameterTypes()[0], "ITEM");
                if (transmissionItem != null) {
                    Object dataType = getDataType.invoke(configComp, transmissionItem, side);
                    if (dataType != null) {
                        return dataType.toString();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @Nullable
    private static Class<?> findTransmissionItemClass() {
        try {
            return Class.forName("mekanism.common.lib.transmitter.TransmissionType", false, MekanismAdapter.class.getClassLoader());
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Nullable
    private static Object getEnumConstant(Class<?> enumClass, String name) {
        if (enumClass == null || !enumClass.isEnum()) {
            return null;
        }
        Object[] constants = enumClass.getEnumConstants();
        if (constants == null) {
            return null;
        }
        for (Object constant : constants) {
            if (constant instanceof Enum<?> e && e.name().equals(name)) {
                return e;
            }
        }
        return null;
    }

    private boolean isContainerEmpty(Object container, double stored) {
        Method isEmpty = findCachedMethod(container.getClass(), "isEmpty");
        if (isEmpty != NO_METHOD) {
            Object val = invokeNoArg(isEmpty, container);
            if (val instanceof Boolean b) {
                return b;
            }
        }
        return stored <= 0.0;
    }

    private double readEnergyValue(Object container, String methodName) {
        Method method = findCachedMethod(container.getClass(), methodName);
        if (method == NO_METHOD) {
            return -1.0;
        }
        Object value = invokeNoArg(method, container);
        if (value == null) {
            return -1.0;
        }
        if (value instanceof Number n) {
            return n.doubleValue();
        }
        // Handle Mekanism FloatingLong or BigDecimal-like objects
        Method doubleValue = findCachedMethod(value.getClass(), "doubleValue");
        if (doubleValue != NO_METHOD) {
            Object num = invokeNoArg(doubleValue, value);
            if (num instanceof Number n) {
                return n.doubleValue();
            }
        }
        Method isZero = findCachedMethod(value.getClass(), "isZero");
        if (isZero != NO_METHOD && Boolean.TRUE.equals(invokeNoArg(isZero, value))) {
            return 0.0;
        }
        return -1.0;
    }

    private Method findCachedMethod(Class<?> owner, String name, Class<?>... params) {
        if (owner == null || name == null) {
            return NO_METHOD;
        }
        if (params.length == 0) {
            return methodCache.computeIfAbsent(
                new MethodKey(owner, name),
                key -> findMethod(key.owner(), key.name())
            );
        }
        for (Class<?> param : params) {
            if (param == null) {
                return NO_METHOD;
            }
        }
        return findMethod(owner, name, params);
    }

    private static BeReflection resolveBeReflection(Class<?> clazz) {
        return new BeReflection(
            findMethod(clazz, "getMultiblock"),
            findMethod(clazz, "canFunction"),
            findMethod(clazz, "getControlType"),
            findMethod(clazz, "getEnergyContainer"),
            findMethod(clazz, "getConfig"),
            findMethod(clazz, "getEjector"),
            findMethod(clazz, "getRecipeCacheLookupMonitor"),
            findMethod(clazz, "getActive"),
            findMethod(clazz, "getOperatingTicks")
        );
    }

    private static Method findMethod(Class<?> clazz, String name, Class<?>... params) {
        Class<?> current = clazz;
        while (current != null && current != Object.class) {
            try {
                Method m = current.getMethod(name, params);
                return m;
            } catch (NoSuchMethodException ignored) {
            }
            try {
                Method m = current.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException | SecurityException ignored) {
            }
            current = current.getSuperclass();
        }
        return NO_METHOD;
    }

    @Nullable
    private static Object invokeNoArg(Method method, Object target) {
        try {
            return method.invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Nullable
    private static Object invokeSingleArg(Method method, Object target, Object arg) {
        try {
            return method.invoke(target, arg);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String resolveBlockId(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return "";
        }
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock());
        return key != null ? key.toString() : "";
    }

    private static String formatEnergy(double value) {
        if (value <= 0.0) {
            return "0";
        }
        return String.valueOf((long) Math.floor(value));
    }

    private static ProviderTargetFinding makeFinding(
        AutopsyCause cause,
        AutopsySeverity severity,
        AutopsyPhase phase,
        ResourceLocation dim,
        BlockPos providerPos,
        @Nullable Direction providerFace,
        BlockPos targetPos,
        String blockName,
        List<String> detailArgs
    ) {
        return new ProviderTargetFinding(
            cause,
            severity,
            phase,
            dim,
            providerPos,
            providerFace,
            targetPos,
            blockName,
            cause.titleKey(),
            List.of(),
            cause.detailKey(),
            detailArgs,
            cause.defaultPriority()
        );
    }

    private static Method findSentinel() {
        try {
            return Object.class.getDeclaredMethod("toString");
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    private record MethodKey(Class<?> owner, String name) {
    }

    private record BeReflection(
        Method getMultiblock,
        Method canFunction,
        Method getControlType,
        Method getEnergyContainer,
        Method getConfig,
        Method getEjector,
        Method getRecipeCacheLookupMonitor,
        Method getActive,
        Method getOperatingTicks
    ) {
    }
}
