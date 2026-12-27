package com.oritong.appliedautopsy.network;

import com.oritong.appliedautopsy.AppliedAutopsy;
import com.oritong.appliedautopsy.api.AutopsyBridges;
import com.oritong.appliedautopsy.api.AutopsyReport;
import com.oritong.appliedautopsy.api.DiagnoseRequest;
import com.oritong.chocomocha_core.api.network.ChocoNetwork;
import com.oritong.chocomocha_core.api.network.NetworkChannel;
import com.oritong.chocomocha_core.api.network.PacketContext;
import com.oritong.chocomocha_core.api.network.PacketDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Network channel bootstrap and helpers backed by Choco Mocha Core's {@link ChocoNetwork}.
 */
public final class AutopsyNetwork {
    private static final String CHANNEL_NAME = "main";
    private static final String PROTOCOL_VERSION = "1";

    private static volatile NetworkChannel channel;

    private AutopsyNetwork() {
    }

    public static synchronized void init() {
        if (channel != null) {
            return;
        }
        NetworkChannel created = ChocoNetwork.createChannel(AppliedAutopsy.MOD_ID, CHANNEL_NAME, PROTOCOL_VERSION);
        created.register(
            AutopsyDiagnoseRequestPacket.TYPE_ID,
            AutopsyDiagnoseRequestPacket.class,
            AutopsyDiagnoseRequestPacket::decode,
            PacketDirection.PLAY_TO_SERVER,
            AutopsyNetwork::handleRequest
        );
        created.register(
            AutopsyDiagnoseResponsePacket.TYPE_ID,
            AutopsyDiagnoseResponsePacket.class,
            AutopsyDiagnoseResponsePacket::decode,
            PacketDirection.PLAY_TO_CLIENT,
            AutopsyNetwork::handleResponse
        );
        channel = created;
    }

    public static void requestDiagnose(DiagnoseRequest request) {
        requestDiagnose(request, null, null);
    }

    /**
     * Dispatches a real read-only diagnosis request packet to the server.
     * The optional anchor/dimension parameters are retained for source compatibility
     * with existing client UI call sites and are ignored in production mode.
     */
    public static void requestDiagnose(
        DiagnoseRequest request,
        @Nullable BlockPos unusedAnchor,
        @Nullable ResourceLocation unusedDimensionId
    ) {
        Objects.requireNonNull(request, "request must not be null");
        requireChannel().sendToServer(new AutopsyDiagnoseRequestPacket(request));
    }

    public static void sendReport(ServerPlayer player, AutopsyReport report) {
        Objects.requireNonNull(player, "player must not be null");
        Objects.requireNonNull(report, "report must not be null");
        requireChannel().sendToPlayer(player, new AutopsyDiagnoseResponsePacket(report));
    }

    private static void handleRequest(AutopsyDiagnoseRequestPacket packet, PacketContext context) {
        ServerPlayer sender = context.sender();
        if (sender == null) {
            return;
        }
        context.enqueueWork(() -> {
            AutopsyReport report = AutopsyBridges.serverDiagnoser().diagnose(sender, packet.request());
            if (report == null) {
                report = AutopsyReport.empty(packet.request().targetKeyId(), packet.request().targetKeyId());
            }
            sendReport(sender, report);
        });
    }

    private static void handleResponse(AutopsyDiagnoseResponsePacket packet, PacketContext context) {
        context.enqueueWork(() -> AutopsyBridges.clientReportReceiver().onReportReceived(packet.report()));
    }

    private static NetworkChannel requireChannel() {
        NetworkChannel current = channel;
        if (current == null) {
            throw new IllegalStateException("AutopsyNetwork has not been initialized yet");
        }
        return current;
    }
}
