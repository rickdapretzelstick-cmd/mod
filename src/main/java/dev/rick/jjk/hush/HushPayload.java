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

    /** Server → a player in the Hush: where they are going ({@link Seek}); an empty name: nowhere. */
    public record Way(String name, String who, int color, Vec3 at) implements CustomPacketPayload {
        public static final Type<Way> TYPE = new Type<>(JJK.id("hush_way"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Way> CODEC = StreamCodec.of((b, p) -> {
            b.writeUtf(p.name);
            b.writeUtf(p.who);
            b.writeInt(p.color);
            Vec3.STREAM_CODEC.encode(b, p.at);
        }, b -> new Way(b.readUtf(), b.readUtf(), b.readInt(), Vec3.STREAM_CODEC.decode(b)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Server → a player who is nobody yet: who there is to become, where that is to be had, and who they have picked ("": nobody). */
    public record Ask(String now, List<One> ones) implements CustomPacketPayload {
        public record One(String id, String place, int far, boolean gone) {}

        public static final Type<Ask> TYPE = new Type<>(JJK.id("hush_ask"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = StreamCodec.of((b, p) -> {
            b.writeUtf(p.now);
            b.writeVarInt(p.ones.size());
            for (One o : p.ones) {
                b.writeUtf(o.id);
                b.writeUtf(o.place);
                b.writeVarInt(o.far);
                b.writeBoolean(o.gone);
            }
        }, b -> {
            String now = b.readUtf();
            int n = Math.min(16, b.readVarInt());
            List<One> l = new ArrayList<>(n);
            for (int i = 0; i < n; i++) l.add(new One(b.readUtf(), b.readUtf(), b.readVarInt(), b.readBoolean()));
            return new Ask(now, l);
        });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** A player → server: that one. */
    public record Pick(String id) implements CustomPacketPayload {
        public static final Type<Pick> TYPE = new Type<>(JJK.id("hush_pick"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Pick> CODEC = StreamCodec.of((b, p) -> b.writeUtf(p.id, 32), b -> new Pick(b.readUtf(32)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
