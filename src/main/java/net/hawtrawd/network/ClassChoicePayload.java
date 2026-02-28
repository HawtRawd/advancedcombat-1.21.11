package net.hawtrawd.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record ClassChoicePayload (String chosenClass) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ClassChoicePayload> TYPE = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("advancedcombat", "class_choice"));

    public static final StreamCodec<FriendlyByteBuf, ClassChoicePayload> CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeUtf(payload.chosenClass()),
            buf -> new ClassChoicePayload(buf.readUtf())
    );

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
