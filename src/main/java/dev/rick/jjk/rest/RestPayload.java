package dev.rick.jjk.rest;

import dev.rick.jjk.JJK;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server → whoever is near: what goes on at a {@link Rest}'s pedestal.
 *
 * @param who  the one pulling
 * @param n    {@link #LIES}: how it is for the one this is sent to; otherwise how many marks the one pulling has
 * @param life how much is left of them
 * @param lift how far out it is
 */
public record RestPayload(int kind, BlockPos at, int rest, int who, int n, float life, float lift) implements CustomPacketPayload {
    /** How it lies there; somebody has hold of it; they have let go for nothing; with a mark; not in time; and it is out. */
    public static final int LIES = 0, PULL = 1, LET_GO = 2, MARKED = 3, DIED = 4, OUT = 5;
    /** {@link #LIES}: there, and how many marks they have on top; cold; not there. */
    public static final int FULL = 0, COLD = 16, GONE = 32;

    public static final Type<RestPayload> TYPE = new Type<>(JJK.id("rest"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RestPayload> CODEC = StreamCodec.of((b, p) -> {
        b.writeByte(p.kind);
        b.writeBlockPos(p.at);
        b.writeByte(p.rest);
        b.writeVarInt(p.who);
        b.writeByte(p.n);
        b.writeFloat(p.life);
        b.writeFloat(p.lift);
    }, b -> new RestPayload(b.readByte(), b.readBlockPos(), b.readByte(), b.readVarInt(), b.readByte(), b.readFloat(), b.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Client → server: still holding on; or not. */
    public record Hold(boolean on) implements CustomPacketPayload {
        public static final Type<Hold> TYPE = new Type<>(JJK.id("rest_hold"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Hold> CODEC = StreamCodec.of((b, p) -> b.writeBoolean(p.on), b -> new Hold(b.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
