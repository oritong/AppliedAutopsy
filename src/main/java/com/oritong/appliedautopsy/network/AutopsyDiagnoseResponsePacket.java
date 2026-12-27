package com.oritong.appliedautopsy.network;

import com.oritong.appliedautopsy.AppliedAutopsy;
import com.oritong.appliedautopsy.api.AutopsyReport;
import com.oritong.chocomocha_core.api.network.NetworkPacket;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/**
 * S2C packet delivering an {@link AutopsyReport} back to the requesting client.
 */
public record AutopsyDiagnoseResponsePacket(AutopsyReport report) implements NetworkPacket {
    public static final ResourceLocation TYPE_ID = AppliedAutopsy.id("diagnose_response");

    public AutopsyDiagnoseResponsePacket {
        Objects.requireNonNull(report, "report must not be null");
    }

    @Override
    public ResourceLocation typeId() {
        return TYPE_ID;
    }

    @Override
    public void encode(FriendlyByteBuf buffer) {
        report.encode(buffer);
    }

    public static AutopsyDiagnoseResponsePacket decode(FriendlyByteBuf buffer) {
        return new AutopsyDiagnoseResponsePacket(AutopsyReport.decode(buffer));
    }
}
