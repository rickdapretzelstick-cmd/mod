package dev.rick.jjk.progression.level;

import dev.rick.jjk.JJK;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server → owner: their level as this fighter (0: levels aren't for them), the way to the next, and whether the big fight is won. */
public record LevelPayload(String fighter, int level, float share, boolean proven) implements CustomPacketPayload {
    public static final Type<LevelPayload> TYPE = new Type<>(JJK.id("level"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LevelPayload> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeUtf(p.fighter);
        buf.writeVarInt(p.level);
        buf.writeFloat(p.share);
        buf.writeBoolean(p.proven);
    }, buf -> new LevelPayload(buf.readUtf(), buf.readVarInt(), buf.readFloat(), buf.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
