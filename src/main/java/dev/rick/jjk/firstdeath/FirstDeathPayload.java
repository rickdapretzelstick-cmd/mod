package dev.rick.jjk.firstdeath;

import dev.rick.jjk.JJK;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.Nullable;

/**
 * Server → everyone near: a first death's {@code stage}. CHOICE: the two of them have stopped ({@code ticks} to choose, 0
 * for as long as they like; {@code taken} the thoughts someone else already is, {@code open} the ones they carry the item
 * of). SCENE: it plays as {@code staging} says.
 * END: it is over. {@code start} is the game time it began; {@code still}: nobody else is about, so everything around
 * hangs with them.
 */
public record FirstDeathPayload(int stage, int hero, int foe, long start, int ticks, int taken, int open, boolean still,
                                @Nullable Staging staging) implements CustomPacketPayload {
    public static final int CHOICE = 0, SCENE = 1, END = 2;
    public static final Type<FirstDeathPayload> TYPE = new Type<>(JJK.id("first_death"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FirstDeathPayload> CODEC = StreamCodec.of((b, p) -> {
        b.writeByte(p.stage);
        b.writeVarInt(p.hero);
        b.writeVarInt(p.foe + 1);
        b.writeLong(p.start);
        b.writeVarInt(p.ticks);
        b.writeVarInt(p.taken);
        b.writeVarInt(p.open);
        b.writeBoolean(p.still);
        b.writeBoolean(p.staging != null);
        if (p.staging != null) p.staging.write(b);
    }, b -> new FirstDeathPayload(b.readByte(), b.readVarInt(), b.readVarInt() - 1, b.readLong(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readBoolean(),
            b.readBoolean() ? Staging.read(b) : null));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
