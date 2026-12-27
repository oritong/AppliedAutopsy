package com.oritong.appliedautopsy.api;

/**
 * Enumerated root causes identified by Applied Autopsy's read-only diagnostic engine.
 */
public enum AutopsyCause {
    CHUNK_UNLOADED(
        AutopsySeverity.ERROR,
        AutopsyPhase.PUSH_FAILED,
        AutopsyIconSpec.CAUSE_CHUNK,
        AutopsyLangKeys.CAUSE_CHUNK_UNLOADED_TITLE,
        AutopsyLangKeys.CAUSE_CHUNK_UNLOADED_DETAIL,
        100
    ),
    MISSING_TARGET(
        AutopsySeverity.ERROR,
        AutopsyPhase.PUSH_FAILED,
        AutopsyIconSpec.CAUSE_MISSING,
        AutopsyLangKeys.CAUSE_MISSING_TARGET_TITLE,
        AutopsyLangKeys.CAUSE_MISSING_TARGET_DETAIL,
        95
    ),
    NO_POWER(
        AutopsySeverity.ERROR,
        AutopsyPhase.RETURN_PENDING,
        AutopsyIconSpec.CAUSE_POWER,
        AutopsyLangKeys.CAUSE_NO_POWER_TITLE,
        AutopsyLangKeys.CAUSE_NO_POWER_DETAIL,
        90
    ),
    STRUCTURE_INVALID(
        AutopsySeverity.ERROR,
        AutopsyPhase.RETURN_PENDING,
        AutopsyIconSpec.CAUSE_STRUCTURE,
        AutopsyLangKeys.CAUSE_STRUCTURE_INVALID_TITLE,
        AutopsyLangKeys.CAUSE_STRUCTURE_INVALID_DETAIL,
        85
    ),
    OUTPUT_FULL(
        AutopsySeverity.ERROR,
        AutopsyPhase.RETURN_PENDING,
        AutopsyIconSpec.CAUSE_JAMMED,
        AutopsyLangKeys.CAUSE_OUTPUT_FULL_TITLE,
        AutopsyLangKeys.CAUSE_OUTPUT_FULL_DETAIL,
        80
    ),
    RECIPE_MISMATCH(
        AutopsySeverity.ERROR,
        AutopsyPhase.RETURN_PENDING,
        AutopsyIconSpec.CAUSE_RECIPE,
        AutopsyLangKeys.CAUSE_RECIPE_MISMATCH_TITLE,
        AutopsyLangKeys.CAUSE_RECIPE_MISMATCH_DETAIL,
        75
    ),
    REDSTONE_LOCKED(
        AutopsySeverity.WARNING,
        AutopsyPhase.PUSH_FAILED,
        AutopsyIconSpec.CAUSE_LOCKED,
        AutopsyLangKeys.CAUSE_REDSTONE_LOCKED_TITLE,
        AutopsyLangKeys.CAUSE_REDSTONE_LOCKED_DETAIL,
        70
    ),
    BLOCKING_MODE_STALLED(
        AutopsySeverity.WARNING,
        AutopsyPhase.PUSH_FAILED,
        AutopsyIconSpec.CAUSE_LOCKED,
        AutopsyLangKeys.CAUSE_BLOCKING_MODE_STALLED_TITLE,
        AutopsyLangKeys.CAUSE_BLOCKING_MODE_STALLED_DETAIL,
        65
    ),
    SEND_LIST_BACKLOG(
        AutopsySeverity.WARNING,
        AutopsyPhase.PUSH_FAILED,
        AutopsyIconSpec.CAUSE_RECIPE,
        AutopsyLangKeys.CAUSE_SEND_LIST_BACKLOG_TITLE,
        AutopsyLangKeys.CAUSE_SEND_LIST_BACKLOG_DETAIL,
        60
    ),
    PASSIVE_BUFFER_STALLED(
        AutopsySeverity.WARNING,
        AutopsyPhase.RETURN_PENDING,
        AutopsyIconSpec.CAUSE_JAMMED,
        AutopsyLangKeys.CAUSE_PASSIVE_BUFFER_STALLED_TITLE,
        AutopsyLangKeys.CAUSE_PASSIVE_BUFFER_STALLED_DETAIL,
        55
    ),
    NO_RETURN_PATH(
        AutopsySeverity.WARNING,
        AutopsyPhase.RETURN_PENDING,
        AutopsyIconSpec.CAUSE_MISSING,
        AutopsyLangKeys.CAUSE_NO_RETURN_PATH_TITLE,
        AutopsyLangKeys.CAUSE_NO_RETURN_PATH_DETAIL,
        50
    ),
    UNKNOWN_STALL(
        AutopsySeverity.WARNING,
        AutopsyPhase.RETURN_PENDING,
        AutopsyIconSpec.CAUSE_MISSING,
        AutopsyLangKeys.CAUSE_UNKNOWN_STALL_TITLE,
        AutopsyLangKeys.CAUSE_UNKNOWN_STALL_DETAIL,
        20
    ),
    WORKING_SLOW(
        AutopsySeverity.OK,
        AutopsyPhase.HEALTHY,
        AutopsyIconSpec.CAUSE_WORKING,
        AutopsyLangKeys.CAUSE_WORKING_SLOW_TITLE,
        AutopsyLangKeys.CAUSE_WORKING_SLOW_DETAIL,
        10
    );

    private final AutopsySeverity severity;
    private final AutopsyPhase defaultPhase;
    private final AutopsyIconSpec icon;
    private final String titleKey;
    private final String detailKey;
    private final int defaultPriority;

    AutopsyCause(
        AutopsySeverity severity,
        AutopsyPhase defaultPhase,
        AutopsyIconSpec icon,
        String titleKey,
        String detailKey,
        int defaultPriority
    ) {
        this.severity = severity;
        this.defaultPhase = defaultPhase;
        this.icon = icon;
        this.titleKey = titleKey;
        this.detailKey = detailKey;
        this.defaultPriority = defaultPriority;
    }

    public AutopsySeverity severity() {
        return severity;
    }

    public AutopsyPhase defaultPhase() {
        return defaultPhase;
    }

    public AutopsyIconSpec icon() {
        return icon;
    }

    public String titleKey() {
        return titleKey;
    }

    public String detailKey() {
        return detailKey;
    }

    public int defaultPriority() {
        return defaultPriority;
    }

    public static AutopsyCause byOrdinalSafe(int ordinal) {
        AutopsyCause[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : UNKNOWN_STALL;
    }
}
