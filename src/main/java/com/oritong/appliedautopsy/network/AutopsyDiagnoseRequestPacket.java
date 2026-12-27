package com.oritong.appliedautopsy.network;

import com.oritong.appliedautopsy.AppliedAutopsy;
import com.oritong.appliedautopsy.api.DiagnoseRequest;
import com.oritong.chocomocha_core.api.network.NetworkPacket;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/**
 * C2S packet requesting a read-only crafting CPU diagnosis.
 */
public record AutopsyDiagnoseRequestPacket(DiagnoseRequest request) implements NetworkPacket {
    public static final ResourceLocation TYPE_ID = AppliedAutopsy.id("diagnose_request");

    public AutopsyDiagnoseRequestPacket {
        Objects.requireNonNull(request, "request must not be null");
    }

    @Override
    public ResourceLocation typeId() {
        return TYPE_ID;
    }

    @Override
    public void encode(FriendlyByteBuf buffer) {
        request.encode(buffer);
    }

    public static AutopsyDiagnoseRequestPacket decode(FriendlyByteBuf buffer) {
        return new AutopsyDiagnoseRequestPacket(DiagnoseRequest.decode(buffer));
    }
}
