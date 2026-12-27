package com.oritong.appliedautopsy.server;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AmountFormat;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import com.oritong.appliedautopsy.api.AutopsyPhase;
import com.oritong.appliedautopsy.api.AutopsyReport;
import com.oritong.appliedautopsy.api.AutopsySeverity;
import com.oritong.appliedautopsy.api.ParallelSummary;
import com.oritong.appliedautopsy.compat.MekanismAdapter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerLogicTest {
    private static final ResourceLocation OVERWORLD = ResourceLocation.fromNamespaceAndPath("minecraft", "overworld");

    @Test
    void diagnosticCacheRespectsTtlExpiryAndBoundedEviction() {
        DiagnosticCache cache = new DiagnosticCache();
        DiagnosticCache.CacheKey key = DiagnosticCache.keyOf(
            OVERWORLD, new BlockPos(0, 64, 0), new BlockPos(2, 66, 2), 123, "ae2:i|minecraft:iron_ingot"
        );
        AutopsyReport report = new AutopsyReport(
            "ae2:i|minecraft:iron_ingot",
            "Iron Ingot",
            64,
            10,
            1_000L,
            AutopsySeverity.WARNING,
            new ParallelSummary(2, 1, 1, 0),
            List.of(),
            false
        );

        cache.put(key, report, 2, 1_000L);
        assertEquals(1, cache.size());

        AutopsyReport hit = cache.getIfValid(key, 2_500L);
        assertNotNull(hit);
        assertTrue(hit.fromCache(), "Cached reports must be flagged fromCache=true");
        assertEquals("Iron Ingot", hit.targetDisplayName());

        // Expired at t = 3_000ms (ttl = 2s)
        assertNull(cache.getIfValid(key, 3_000L));
        assertEquals(0, cache.size(), "Expired entry should be removed on lookup");

        // Bounded eviction beyond MAX_ENTRIES
        for (int i = 0; i < DiagnosticCache.MAX_ENTRIES + 25; i++) {
            DiagnosticCache.CacheKey k = DiagnosticCache.keyOf(
                OVERWORLD, new BlockPos(i, 64, 0), new BlockPos(i, 65, 0), i, "key:" + i
            );
            cache.put(k, report, 10 + i, 10_000L);
        }
        assertEquals(DiagnosticCache.MAX_ENTRIES, cache.size());

        // Oldest entries (lowest TTL) must have been evicted
        DiagnosticCache.CacheKey oldest = DiagnosticCache.keyOf(
            OVERWORLD, new BlockPos(0, 64, 0), new BlockPos(0, 65, 0), 0, "key:0"
        );
        assertNull(cache.getIfValid(oldest, 10_500L));

        DiagnosticCache.CacheKey newest = DiagnosticCache.keyOf(
            OVERWORLD,
            new BlockPos(DiagnosticCache.MAX_ENTRIES + 24, 64, 0),
            new BlockPos(DiagnosticCache.MAX_ENTRIES + 24, 65, 0),
            DiagnosticCache.MAX_ENTRIES + 24,
            "key:" + (DiagnosticCache.MAX_ENTRIES + 24)
        );
        assertNotNull(cache.getIfValid(newest, 10_500L));

        cache.clear();
        assertEquals(0, cache.size());
    }

    @Test
    void keyMatcherSupportsCanonicalAndFallbackIds() {
        assertEquals("", KeyMatcher.normalize(null));
        assertEquals("ae2:i|minecraft:iron_ingot", KeyMatcher.normalize("  ae2:i|minecraft:iron_ingot  "));

        AEKey fakeItem = new TestAeKey("ae2:i", "minecraft:iron_ingot", "Iron Ingot");
        assertEquals("ae2:i|minecraft:iron_ingot", KeyMatcher.formatKeyId(fakeItem));
        assertTrue(KeyMatcher.matches(fakeItem, "ae2:i|minecraft:iron_ingot"));
        assertTrue(KeyMatcher.matches(fakeItem, "minecraft:iron_ingot"));
        assertTrue(KeyMatcher.matches(fakeItem, ""));
        assertFalse(KeyMatcher.matches(fakeItem, "ae2:f|minecraft:iron_ingot"));
        assertFalse(KeyMatcher.matches(fakeItem, "minecraft:gold_ingot"));
        assertFalse(KeyMatcher.matches(null, "minecraft:iron_ingot"));

        GenericStack primaryOutput = new GenericStack(fakeItem, 1L);
        IPatternDetails pattern = (IPatternDetails) Proxy.newProxyInstance(
            IPatternDetails.class.getClassLoader(),
            new Class<?>[]{IPatternDetails.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "getPrimaryOutput" -> primaryOutput;
                case "getOutputs" -> List.of(primaryOutput);
                default -> null;
            }
        );
        assertTrue(KeyMatcher.patternMatches(pattern, "ae2:i|minecraft:iron_ingot"));
        assertTrue(KeyMatcher.patternMatches(pattern, "minecraft:iron_ingot"));
        assertFalse(KeyMatcher.patternMatches(pattern, "minecraft:diamond"));
    }

    @Test
    void mekanismAdapterFailsGracefullyWhenModAbsent() {
        MekanismAdapter adapter = new MekanismAdapter();
        assertEquals("mekanism", adapter.id());
        assertFalse(adapter.isAvailable());
        Optional<?> finding = adapter.inspect(
            null, BlockPos.ZERO, Direction.NORTH, BlockPos.ZERO.north(), Direction.SOUTH, AutopsyPhase.RETURN_PENDING
        );
        assertTrue(finding.isEmpty());
    }

    private static final class TestAeKey extends AEKey {
        private final AEKeyType type;
        private final ResourceLocation id;
        private final Component displayName;

        TestAeKey(String typeId, String keyId, String name) {
            this.type = new AEKeyType(ResourceLocation.parse(typeId), TestAeKey.class, Component.literal(typeId)) {
                @Override
                public com.mojang.serialization.MapCodec<? extends AEKey> codec() {
                    return null;
                }

                @Override
                public AEKey readFromPacket(RegistryFriendlyByteBuf input) {
                    return null;
                }

                @Override
                public AEKey loadKeyFromTag(HolderLookup.Provider registries, CompoundTag tag) {
                    return null;
                }
            };
            this.id = ResourceLocation.parse(keyId);
            this.displayName = Component.literal(name);
        }

        @Override
        public AEKeyType getType() {
            return type;
        }

        @Override
        public AEKey dropSecondary() {
            return this;
        }

        @Override
        public CompoundTag toTag(HolderLookup.Provider registries) {
            return new CompoundTag();
        }

        @Override
        public Object getPrimaryKey() {
            return id;
        }

        @Override
        public ResourceLocation getId() {
            return id;
        }

        @Override
        public void addDrops(long amount, List<ItemStack> drops, Level level, BlockPos pos) {
        }

        @Override
        protected Component computeDisplayName() {
            return displayName;
        }

        @Override
        public boolean hasComponents() {
            return false;
        }

        @Override
        public void writeToPacket(RegistryFriendlyByteBuf data) {
        }

        @Override
        public String formatAmount(long amount, AmountFormat format) {
            return Long.toString(amount);
        }
    }
}
