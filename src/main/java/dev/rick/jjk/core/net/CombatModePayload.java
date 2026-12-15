package dev.rick.jjk.core.net;

import dev.rick.jjk.JJK;
import dev.rick.jjk.compat.net.RegistryFriendlyByteBuf;
import dev.rick.jjk.compat.net.ByteBufCodecs;
import dev.rick.jjk.compat.net.StreamCodec;
import dev.rick.jjk.compat.net.CustomPacketPayload;

/**
 * Client → server: whether the player's JJK Combat Mode is on (sent on joining and on every toggle). Off, a drawn cursed
 * tool is holstered, and it comes back out when Combat Mode does.
 */
public record CombatModePayload(boolean on) implements CustomPacketPayload {
    public static final Type<CombatModePayload> TYPE = new Type<>(JJK.id("combat_mode"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CombatModePayload> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, CombatModePayload::on, CombatModePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
