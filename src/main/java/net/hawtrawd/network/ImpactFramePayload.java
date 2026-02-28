package net.hawtrawd.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record ImpactFramePayload() implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ImpactFramePayload> TYPE = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("advancedcombat", "impact_frame"));

    public static final StreamCodec<FriendlyByteBuf, ImpactFramePayload> CODEC = StreamCodec.of(
            (buf, payload) -> {},
            buf -> new ImpactFramePayload()
    );

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return TYPE; }
}