package com.oritong.appliedautopsy.api;

import java.util.List;

/**
 * Client-side bridge implemented by Visual-3D for highlighting provider/target pairs in world.
 */
public interface IWaypointTargetBridge {
    void focusTarget(ProviderTargetFinding finding);

    void focusAll(List<ProviderTargetFinding> findings);

    void clearWaypoints();

    int activeCount();
}
