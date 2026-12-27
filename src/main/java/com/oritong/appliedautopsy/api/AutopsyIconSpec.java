package com.oritong.appliedautopsy.api;

import net.minecraft.resources.ResourceLocation;

/**
 * Single source of truth for all 11 GUI/HUD icon textures and their vertical-strip
 * animation schedules matching {@code assets/appliedautopsy/textures/gui/*.png.mcmeta}.
 *
 * <p>Both Visual-2D and Visual-3D MUST sample a single 16x16 slice using
 * {@link #resolveFrame(long)}, {@link #vOffset(int)}, {@link #v0(int)}, and {@link #v1(int)}.
 */
public enum AutopsyIconSpec {
    MOD_ICON(
        "mod_icon.png", 1, 1,
        new int[]{0},
        new int[]{1}
    ),
    BTN_SCAN(
        "btn_scan.png", 8, 2,
        new int[]{0, 1, 2, 3, 4, 5, 6, 7},
        new int[]{10, 1, 1, 3, 1, 1, 1, 1}
    ),
    BTN_LOCATE(
        "btn_locate.png", 4, 2,
        new int[]{0, 1, 2, 3, 2, 1},
        new int[]{12, 1, 3, 4, 1, 1}
    ),
    CAUSE_POWER(
        "cause_power.png", 4, 2,
        new int[]{0, 1, 2, 3, 2, 1},
        new int[]{8, 3, 4, 2, 5, 3}
    ),
    CAUSE_JAMMED(
        "cause_jammed.png", 4, 2,
        new int[]{0, 1, 2, 1, 3, 0, 1, 2, 3},
        new int[]{12, 1, 3, 1, 2, 6, 1, 1, 1}
    ),
    CAUSE_CHUNK(
        "cause_chunk.png", 6, 3,
        new int[]{0, 1, 2, 3, 4, 5},
        new int[]{6, 1, 1, 5, 4, 1}
    ),
    CAUSE_STRUCTURE(
        "cause_structure.png", 4, 3,
        new int[]{0, 1, 2, 3},
        new int[]{6, 1, 4, 5}
    ),
    CAUSE_MISSING(
        "cause_missing.png", 6, 3,
        new int[]{0, 1, 2, 3, 4, 5},
        new int[]{6, 1, 1, 1, 1, 4}
    ),
    CAUSE_LOCKED(
        "cause_locked.png", 6, 3,
        new int[]{0, 1, 2, 3, 4, 5},
        new int[]{6, 1, 1, 4, 1, 5}
    ),
    CAUSE_RECIPE(
        "cause_recipe.png", 6, 3,
        new int[]{0, 1, 2, 3, 4, 5},
        new int[]{6, 1, 1, 4, 1, 4}
    ),
    CAUSE_WORKING(
        "cause_working.png", 4, 3,
        new int[]{0, 1, 2, 3},
        new int[]{1, 1, 1, 1}
    );

    public static final int FRAME_SIZE = 16;

    private final String fileName;
    private final ResourceLocation texture;
    private final int frameCount;
    private final int defaultFrameTime;
    private final int[] sequenceIndices;
    private final int[] sequenceDurationsTicks;
    private final int totalDurationTicks;

    AutopsyIconSpec(
        String fileName,
        int frameCount,
        int defaultFrameTime,
        int[] sequenceIndices,
        int[] timeMultipliers
    ) {
        if (sequenceIndices.length != timeMultipliers.length || sequenceIndices.length == 0) {
            throw new IllegalArgumentException("Invalid animation schedule for " + fileName);
        }
        this.fileName = fileName;
        this.texture = ResourceLocation.fromNamespaceAndPath("appliedautopsy", "textures/gui/" + fileName);
        this.frameCount = frameCount;
        this.defaultFrameTime = defaultFrameTime;
        this.sequenceIndices = sequenceIndices.clone();
        this.sequenceDurationsTicks = new int[timeMultipliers.length];
        int total = 0;
        for (int i = 0; i < timeMultipliers.length; i++) {
            int ticks = Math.max(1, defaultFrameTime * timeMultipliers[i]);
            this.sequenceDurationsTicks[i] = ticks;
            total += ticks;
        }
        this.totalDurationTicks = total;
    }

    public String fileName() {
        return fileName;
    }

    public ResourceLocation texture() {
        return texture;
    }

    public int frameCount() {
        return frameCount;
    }

    public int textureWidth() {
        return FRAME_SIZE;
    }

    public int textureHeight() {
        return FRAME_SIZE * frameCount;
    }

    public int defaultFrameTime() {
        return defaultFrameTime;
    }

    public int totalDurationTicks() {
        return totalDurationTicks;
    }

    public boolean isAnimated() {
        return frameCount > 1;
    }

    /**
     * Resolves the 0-based vertical frame index for the given game tick count,
     * following the exact {@code .png.mcmeta} timing table.
     */
    public int resolveFrame(long gameTicks) {
        if (frameCount <= 1 || totalDurationTicks <= 1) {
            return 0;
        }
        long mod = Math.floorMod(gameTicks, totalDurationTicks);
        long acc = 0;
        for (int i = 0; i < sequenceDurationsTicks.length; i++) {
            acc += sequenceDurationsTicks[i];
            if (mod < acc) {
                return sequenceIndices[i];
            }
        }
        return sequenceIndices[0];
    }

    /**
     * Pixel V offset inside the vertical strip for 2D {@code GuiGraphics.blit}.
     */
    public int vOffset(int frame) {
        return clampFrame(frame) * FRAME_SIZE;
    }

    /**
     * Normalized top V coordinate inside the vertical strip for 3D quads.
     */
    public float v0(int frame) {
        return (float) clampFrame(frame) / (float) frameCount;
    }

    /**
     * Normalized bottom V coordinate inside the vertical strip for 3D quads.
     */
    public float v1(int frame) {
        return (float) (clampFrame(frame) + 1) / (float) frameCount;
    }

    private int clampFrame(int frame) {
        if (frame <= 0) {
            return 0;
        }
        return Math.min(frame, frameCount - 1);
    }
}
