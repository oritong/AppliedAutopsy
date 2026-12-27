package com.oritong.appliedautopsy.api;

import com.oritong.chocomocha_core.api.config.JsonConfig;
import com.oritong.chocomocha_core.api.platform.ChocoPlatform;

import java.nio.file.Path;

/**
 * Shared JSON configuration managed via Choco Mocha Core's {@link JsonConfig}.
 */
public final class AutopsyConfig {
    private static final String FILE_NAME = "appliedautopsy.json";
    private static volatile JsonConfig<Data> holder;

    private AutopsyConfig() {
    }

    public static synchronized void init() {
        if (holder == null) {
            Path configDir = ChocoPlatform.isBound()
                ? ChocoPlatform.services().configDir()
                : Path.of("config");
            holder = new JsonConfig<>(configDir.resolve(FILE_NAME), Data.class, Data::new);
        }
        holder.load();
    }

    public static Data get() {
        JsonConfig<Data> current = holder;
        if (current == null) {
            init();
            current = holder;
        }
        return current.get();
    }

    public static JsonConfig<Data> config() {
        JsonConfig<Data> current = holder;
        if (current == null) {
            init();
            current = holder;
        }
        return current;
    }

    public static int stagnationThresholdSeconds() {
        return Math.max(1, get().stagnationThresholdSeconds);
    }

    public static int waypointTtlSeconds() {
        return Math.max(5, get().waypointTtlSeconds);
    }

    public static int serverCacheSeconds() {
        return Math.max(0, get().serverCacheSeconds);
    }

    public static boolean enableMockClientData() {
        return get().enableMockClientData;
    }

    public static final class Data {
        public int stagnationThresholdSeconds = 10;
        public int waypointTtlSeconds = 45;
        public int serverCacheSeconds = 2;
        public boolean enableMockClientData = false;
    }
}
