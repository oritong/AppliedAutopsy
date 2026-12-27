package com.oritong.appliedautopsy.api;

/**
 * Diagnostic severity levels and their shared UI / 3D palette values.
 */
public enum AutopsySeverity {
    ERROR(0xE04F5F, 3, AutopsyLangKeys.SEVERITY_ERROR),
    WARNING(0xF2B632, 2, AutopsyLangKeys.SEVERITY_WARNING),
    OK(0x4CD97B, 1, AutopsyLangKeys.SEVERITY_OK);

    /** Fluix purple outline color shared across provider highlights. */
    public static final int PROVIDER_OUTLINE_RGB = 0x8F5BD6;
    /** Dark 1px outline around 4x4 slot indicator pips. */
    public static final int INDICATOR_BORDER_ARGB = 0xFF1B1B22;

    private final int rgb;
    private final int rank;
    private final String langKey;

    AutopsySeverity(int rgb, int rank, String langKey) {
        this.rgb = rgb;
        this.rank = rank;
        this.langKey = langKey;
    }

    public int rgb() {
        return rgb;
    }

    public int argbOpaque() {
        return 0xFF000000 | rgb;
    }

    public int argb(int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return (clamped << 24) | rgb;
    }

    public int priorityRank() {
        return rank;
    }

    public String langKey() {
        return langKey;
    }

    public static AutopsySeverity worst(AutopsySeverity a, AutopsySeverity b) {
        if (a == null) {
            return b == null ? OK : b;
        }
        if (b == null) {
            return a;
        }
        return a.rank >= b.rank ? a : b;
    }

    public static AutopsySeverity byOrdinalSafe(int ordinal) {
        AutopsySeverity[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : WARNING;
    }
}
