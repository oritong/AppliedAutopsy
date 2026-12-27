package com.oritong.appliedautopsy.api;

import java.util.List;
import java.util.Objects;

/**
 * Thread-safe global bridge registry decoupling Core, Server, Visual-2D, and Visual-3D.
 * Defaults to safe no-op implementations so each module compiles and runs independently.
 */
public final class AutopsyBridges {
    private static final IWaypointTargetBridge NOOP_WAYPOINTS = new IWaypointTargetBridge() {
        @Override
        public void focusTarget(ProviderTargetFinding finding) {
        }

        @Override
        public void focusAll(List<ProviderTargetFinding> findings) {
        }

        @Override
        public void clearWaypoints() {
        }

        @Override
        public int activeCount() {
            return 0;
        }
    };

    private static final IServerDiagnoser NOOP_DIAGNOSER = (player, request) ->
        AutopsyReport.empty(request.targetKeyId(), request.targetKeyId());

    private static final IClientReportReceiver NOOP_RECEIVER = report -> {
    };

    private static volatile IWaypointTargetBridge waypointBridge = NOOP_WAYPOINTS;
    private static volatile IServerDiagnoser serverDiagnoser = NOOP_DIAGNOSER;
    private static volatile IClientReportReceiver clientReportReceiver = NOOP_RECEIVER;

    private AutopsyBridges() {
    }

    public static IWaypointTargetBridge waypoints() {
        return waypointBridge;
    }

    public static void setWaypointBridge(IWaypointTargetBridge bridge) {
        waypointBridge = Objects.requireNonNull(bridge, "waypointBridge must not be null");
    }

    public static IServerDiagnoser serverDiagnoser() {
        return serverDiagnoser;
    }

    public static void setServerDiagnoser(IServerDiagnoser diagnoser) {
        serverDiagnoser = Objects.requireNonNull(diagnoser, "serverDiagnoser must not be null");
    }

    public static IClientReportReceiver clientReportReceiver() {
        return clientReportReceiver;
    }

    public static void setClientReportReceiver(IClientReportReceiver receiver) {
        clientReportReceiver = Objects.requireNonNull(receiver, "clientReportReceiver must not be null");
    }

    public static void resetDefaults() {
        waypointBridge = NOOP_WAYPOINTS;
        serverDiagnoser = NOOP_DIAGNOSER;
        clientReportReceiver = NOOP_RECEIVER;
    }
}
