package dev.rick.jjk.core.net;

import dev.rick.jjk.JJK;
import dev.rick.jjk.compat.net.RegistryFriendlyByteBuf;
import dev.rick.jjk.compat.net.StreamCodec;
import dev.rick.jjk.compat.net.CustomPacketPayload;

/** Client → server: switch between the innate technique's moveset and the equipped cursed tool's. The server decides. */
public record MovesetSwitchPayload() implements CustomPacketPayload {
    public static final Type<MovesetSwitchPayload> TYPE = new Type<>(JJK.id("moveset_switch"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MovesetSwitchPayload> CODEC = StreamCodec.unit(new MovesetSwitchPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
