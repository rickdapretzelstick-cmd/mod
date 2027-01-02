package dev.rick.jjk.bearer;

import dev.rick.jjk.JJK;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Server → whoever has walked into the detention centre's hall ({@link Chamber}): what of it they are shown, and where the middle of that hall's floor is. */
public record ChamberPayload(int kind, Vec3 floor) implements CustomPacketPayload {
    /** They walk in, and look round; the light only goes out (they have been here before); they are in the other one, and it makes its entrance;
     * they are in the other one; that was it. */
    public static final int WALK = 0, DARK = 1, ENTERS = 2, THERE = 3, OFF = 4;
    /** How long the walk in is, and how long the light takes to go. */
    public static final int WALKS = 116, DIMS = 14;

    public static final Type<ChamberPayload> TYPE = new Type<>(JJK.id("chamber"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ChamberPayload> CODEC = StreamCodec.of((b, p) -> {
        b.writeByte(p.kind);
        Vec3.STREAM_CODEC.encode(b, p.floor);
    }, b -> new ChamberPayload(b.readByte(), Vec3.STREAM_CODEC.decode(b)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
