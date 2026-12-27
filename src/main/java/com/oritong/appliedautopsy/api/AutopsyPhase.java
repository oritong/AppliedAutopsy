package com.oritong.appliedautopsy.api;

/**
 * Stage in the pattern-provider push/return lifecycle where a finding applies.
 */
public enum AutopsyPhase {
    PUSH_FAILED(AutopsyLangKeys.PHASE_PUSH_FAILED),
    RETURN_PENDING(AutopsyLangKeys.PHASE_RETURN_PENDING),
    HEALTHY(AutopsyLangKeys.PHASE_HEALTHY);

    private final String langKey;

    AutopsyPhase(String langKey) {
        this.langKey = langKey;
    }

    public String langKey() {
        return langKey;
    }

    public static AutopsyPhase byOrdinalSafe(int ordinal) {
        AutopsyPhase[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : RETURN_PENDING;
    }
}
