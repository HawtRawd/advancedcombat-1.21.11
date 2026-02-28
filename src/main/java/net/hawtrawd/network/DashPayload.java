package net.hawtrawd.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record DashPayload() implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<DashPayload> TYPE = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("advancedcombat", "dash"));

    public static final StreamCodec<FriendlyByteBuf, DashPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {}, // Nothing to write
            buf -> new DashPayload() // Nothing to read
    );

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}