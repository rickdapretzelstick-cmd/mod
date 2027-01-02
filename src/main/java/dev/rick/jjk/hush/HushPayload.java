package dev.rick.jjk.hush;

import dev.rick.jjk.JJK;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Server → everyone near: what a talisman's circle or curtain at {@code at} is doing ({@code id}: whose, or which). */
public record HushPayload(int kind, int id, Vec3 at) implements CustomPacketPayload {
    /** Somebody (entity {@code id}) holds a talisman up; they let go of it. */
    public static final int GATHER = 0, LET_GO = 1;
    /** The curtain falls; it lifts again; you are being taken across; it lifts on the other side. */
    public static final int FALL = 2, LIFT = 3, TAKEN = 4, ARRIVE = 5;
    /** You step into a standing gate's veil; you step out of it. */
    public static final int VEIL = 6, NO_VEIL = 7;
    /** A curtain stands over {@code at}, held up by a stake; its stake is broken. (Neither is ever said twice of one that is as it was.) */
    public static final int STANDS = 8, BREAKS = 9;

    public static final Type<HushPayload> TYPE = new Type<>(JJK.id("hush"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HushPayload> CODEC = StreamCodec.of((b, p) -> {
        b.writeByte(p.kind);
        b.writeVarInt(p.id);
        Vec3.STREAM_CODEC.encode(b, p.at);
    }, b -> new HushPayload(b.readByte(), b.readVarInt(), Vec3.STREAM_CODEC.decode(b)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Server → a player in the Hush: where the lights over the nearest gates are. */
    public record Gates(List<Vec3> lights) implements CustomPacketPayload {
        public static final Type<Gates> TYPE = new Type<>(JJK.id("hush_gates"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Gates> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.lights.size());
            p.lights.forEach(v -> Vec3.STREAM_CODEC.encode(b, v));
        }, b -> {
            int n = Math.min(16, b.readVarInt());
            List<Vec3> l = new ArrayList<>(n);
            for (int i = 0; i < n; i++) l.add(Vec3.STREAM_CODEC.decode(b));
            return new Gates(l);
        });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
