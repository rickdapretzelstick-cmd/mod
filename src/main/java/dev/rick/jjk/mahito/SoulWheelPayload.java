package dev.rick.jjk.mahito;

import dev.rick.jjk.JJK;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client → server: Mahito's wheel. Pick a place on it, forget what is kept there, keep the last one he
 * transfigured, or change what becomes of players (they live on in the new body, or die). POWER is a transfigured player's: what
 * their body can do. */
public record SoulWheelPayload(int what, int place) implements CustomPacketPayload {
    public static final int PICK = 0, KEEP = 1, FORGET = 2, MERCY = 3, POWER = 4;
    public static final Type<SoulWheelPayload> TYPE = new Type<>(JJK.id("soul_wheel"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SoulWheelPayload> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeByte(p.what);
        buf.writeByte(p.place);
    }, buf -> new SoulWheelPayload(buf.readByte(), buf.readByte()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
