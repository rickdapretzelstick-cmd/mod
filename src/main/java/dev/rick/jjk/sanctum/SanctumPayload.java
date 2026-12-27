package dev.rick.jjk.sanctum;

import dev.rick.jjk.JJK;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.Nullable;

/** Server → everyone near: {@code hero}'s scene in a sanctum began at game time {@code start}, or (no {@code stage}) is over. */
public record SanctumPayload(int hero, long start, @Nullable Stage stage) implements CustomPacketPayload {
    public static final Type<SanctumPayload> TYPE = new Type<>(JJK.id("sanctum"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SanctumPayload> CODEC = StreamCodec.of((b, p) -> {
        b.writeVarInt(p.hero);
        b.writeLong(p.start);
        b.writeBoolean(p.stage != null);
        if (p.stage != null) p.stage.write(b);
    }, b -> new SanctumPayload(b.readVarInt(), b.readLong(), b.readBoolean() ? Stage.read(b) : null));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Client → server: straight to the end of it. */
    public record Skip() implements CustomPacketPayload {
        public static final Type<Skip> TYPE = new Type<>(JJK.id("sanctum_skip"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Skip> CODEC = StreamCodec.unit(new Skip());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
