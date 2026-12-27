package com.oritong.appliedautopsy.api;

/**
 * Frozen translation keys shared across Server, Visual-2D, and Visual-3D.
 * Phrasing must stay restrained, concise, and AE2/Jade-native.
 */
public final class AutopsyLangKeys {
    private AutopsyLangKeys() {
    }

    // UI chrome & buttons
    public static final String UI_SCAN_BUTTON = "gui.appliedautopsy.scan_button";
    public static final String UI_SCAN_BUTTON_TOOLTIP = "gui.appliedautopsy.scan_button.tooltip";
    public static final String UI_REPORT_TITLE = "gui.appliedautopsy.report.title";
    public static final String UI_REPORT_CLOSE = "gui.appliedautopsy.report.close";
    public static final String UI_REPORT_LOCATE = "gui.appliedautopsy.report.locate";
    public static final String UI_REPORT_LOCATE_ALL = "gui.appliedautopsy.report.locate_all";
    public static final String UI_REPORT_RESCAN = "gui.appliedautopsy.report.rescan";
    public static final String UI_REPORT_LOADING = "gui.appliedautopsy.report.loading";
    public static final String UI_REPORT_EMPTY = "gui.appliedautopsy.report.empty";
    public static final String UI_REPORT_CACHED = "gui.appliedautopsy.report.cached";
    public static final String UI_REPORT_TARGET_PROGRESS = "gui.appliedautopsy.report.target_progress";
    public static final String UI_REPORT_COORDS = "gui.appliedautopsy.report.coords";
    public static final String UI_REPORT_NO_TARGET = "gui.appliedautopsy.report.no_target";
    public static final String UI_REPORT_MOCK_BADGE = "gui.appliedautopsy.report.mock_badge";

    // Parallel summary bar
    public static final String SUMMARY_BAR = "gui.appliedautopsy.summary.bar";
    public static final String SUMMARY_NORMAL = "gui.appliedautopsy.summary.normal";
    public static final String SUMMARY_ANOMALY = "gui.appliedautopsy.summary.anomaly";
    public static final String SUMMARY_UNLOADED = "gui.appliedautopsy.summary.unloaded";

    // Slot hover tooltips
    public static final String TOOLTIP_STAGNANT_HEADER = "tooltip.appliedautopsy.stagnant.header";
    public static final String TOOLTIP_STAGNANT_DURATION = "tooltip.appliedautopsy.stagnant.duration";
    public static final String TOOLTIP_STAGNANT_HINT = "tooltip.appliedautopsy.stagnant.hint";

    // Severity & phase labels
    public static final String SEVERITY_ERROR = "severity.appliedautopsy.error";
    public static final String SEVERITY_WARNING = "severity.appliedautopsy.warning";
    public static final String SEVERITY_OK = "severity.appliedautopsy.ok";

    public static final String PHASE_PUSH_FAILED = "phase.appliedautopsy.push_failed";
    public static final String PHASE_RETURN_PENDING = "phase.appliedautopsy.return_pending";
    public static final String PHASE_HEALTHY = "phase.appliedautopsy.healthy";

    // Cause titles
    public static final String CAUSE_CHUNK_UNLOADED_TITLE = "cause.appliedautopsy.chunk_unloaded.title";
    public static final String CAUSE_MISSING_TARGET_TITLE = "cause.appliedautopsy.missing_target.title";
    public static final String CAUSE_REDSTONE_LOCKED_TITLE = "cause.appliedautopsy.redstone_locked.title";
    public static final String CAUSE_BLOCKING_MODE_STALLED_TITLE = "cause.appliedautopsy.blocking_mode_stalled.title";
    public static final String CAUSE_SEND_LIST_BACKLOG_TITLE = "cause.appliedautopsy.send_list_backlog.title";
    public static final String CAUSE_PASSIVE_BUFFER_STALLED_TITLE = "cause.appliedautopsy.passive_buffer_stalled.title";
    public static final String CAUSE_NO_POWER_TITLE = "cause.appliedautopsy.no_power.title";
    public static final String CAUSE_OUTPUT_FULL_TITLE = "cause.appliedautopsy.output_full.title";
    public static final String CAUSE_STRUCTURE_INVALID_TITLE = "cause.appliedautopsy.structure_invalid.title";
    public static final String CAUSE_RECIPE_MISMATCH_TITLE = "cause.appliedautopsy.recipe_mismatch.title";
    public static final String CAUSE_NO_RETURN_PATH_TITLE = "cause.appliedautopsy.no_return_path.title";
    public static final String CAUSE_WORKING_SLOW_TITLE = "cause.appliedautopsy.working_slow.title";
    public static final String CAUSE_UNKNOWN_STALL_TITLE = "cause.appliedautopsy.unknown_stall.title";

    // Cause details
    public static final String CAUSE_CHUNK_UNLOADED_DETAIL = "cause.appliedautopsy.chunk_unloaded.detail";
    public static final String CAUSE_MISSING_TARGET_DETAIL = "cause.appliedautopsy.missing_target.detail";
    public static final String CAUSE_REDSTONE_LOCKED_DETAIL = "cause.appliedautopsy.redstone_locked.detail";
    public static final String CAUSE_BLOCKING_MODE_STALLED_DETAIL = "cause.appliedautopsy.blocking_mode_stalled.detail";
    public static final String CAUSE_SEND_LIST_BACKLOG_DETAIL = "cause.appliedautopsy.send_list_backlog.detail";
    public static final String CAUSE_PASSIVE_BUFFER_STALLED_DETAIL = "cause.appliedautopsy.passive_buffer_stalled.detail";
    public static final String CAUSE_NO_POWER_DETAIL = "cause.appliedautopsy.no_power.detail";
    public static final String CAUSE_OUTPUT_FULL_DETAIL = "cause.appliedautopsy.output_full.detail";
    public static final String CAUSE_STRUCTURE_INVALID_DETAIL = "cause.appliedautopsy.structure_invalid.detail";
    public static final String CAUSE_RECIPE_MISMATCH_DETAIL = "cause.appliedautopsy.recipe_mismatch.detail";
    public static final String CAUSE_NO_RETURN_PATH_DETAIL = "cause.appliedautopsy.no_return_path.detail";
    public static final String CAUSE_WORKING_SLOW_DETAIL = "cause.appliedautopsy.working_slow.detail";
    public static final String CAUSE_UNKNOWN_STALL_DETAIL = "cause.appliedautopsy.unknown_stall.detail";

    // 3D HUD & labels
    public static final String HUD_DISTANCE_METERS = "hud.appliedautopsy.distance_meters";
    public static final String HUD_CLUSTER_SUFFIX = "hud.appliedautopsy.cluster_suffix";
    public static final String HUD_WAYPOINT_CLEARED = "hud.appliedautopsy.waypoint_cleared";
    public static final String HUD_WAYPOINT_CROSS_DIM = "hud.appliedautopsy.waypoint_cross_dim";
    public static final String HUD_WAYPOINT_ACTIVE = "hud.appliedautopsy.waypoint_active";

    // Chat feedback
    public static final String CHAT_CROSS_DIM = "chat.appliedautopsy.cross_dim";
    public static final String CHAT_NO_ACTIVE_CPU = "chat.appliedautopsy.no_active_cpu";
    public static final String CHAT_DIAGNOSE_RATE_LIMITED = "chat.appliedautopsy.rate_limited";

    // Keybinds
    public static final String KEYBIND_CATEGORY = "key.categories.appliedautopsy";
    public static final String KEYBIND_CLEAR_WAYPOINTS = "key.appliedautopsy.clear_waypoints";
}
