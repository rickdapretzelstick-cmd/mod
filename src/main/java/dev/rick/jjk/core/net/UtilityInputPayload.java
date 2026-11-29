package dev.rick.jjk.core.net;

import dev.rick.jjk.JJK;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client → server: a utility key (an {@link dev.rick.jjk.core.ability.AbilitySlot} ordinal: the Special or the
 * Awakening key) pressed or released in Vanilla Minecraft mode. The server answers only if the player really is in
 * Vanilla mode; see {@link dev.rick.jjk.core.utility.Utilities}.
 */
public record UtilityInputPayload(int slot, boolean pressed) implements CustomPacketPayload {
    public static final Type<UtilityInputPayload> TYPE = new Type<>(JJK.id("utility_input"));
    public static final StreamCodec<RegistryFriendlyByteBuf, UtilityInputPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, UtilityInputPayload::slot, ByteBufCodecs.BOOL, UtilityInputPayload::pressed, UtilityInputPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
