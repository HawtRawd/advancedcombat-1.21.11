package net.hawtrawd.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record BlockStatePayload(boolean isBlocking) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<BlockStatePayload> TYPE = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("advancedcombat", "block_state"));

    public static final StreamCodec<FriendlyByteBuf, BlockStatePayload> CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeBoolean(payload.isBlocking()),
            buf -> new BlockStatePayload(buf.readBoolean())
    );

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}