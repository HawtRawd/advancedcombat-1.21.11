package net.hawtrawd.network;

import net.hawtrawd.combat.CombatState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record CombatSyncPayload (float stamina, int comboCount, int comboTimer,  int specialCooldown, String className, int zoneTimer, int critState) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<CombatSyncPayload> TYPE = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("advancedcombat", "combat_sync"));

    public static final StreamCodec<FriendlyByteBuf, CombatSyncPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeFloat(payload.stamina());
                buf.writeInt(payload.comboCount());
                buf.writeInt(payload.comboTimer());
                buf.writeInt(payload.specialCooldown());
                buf.writeUtf(payload.className());
                buf.writeInt(payload.zoneTimer());
                buf.writeInt(payload.critState());
            },
            buf -> new CombatSyncPayload(
                    buf.readFloat(),
                    buf.readInt(),
                    buf.readInt(),
                    buf.readInt(),
                    buf.readUtf(),
                    buf.readInt(),
                    buf.readInt()
            ) // Read the string!
    );

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

