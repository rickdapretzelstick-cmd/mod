package dev.rick.jjk.mahito;

import dev.rick.jjk.JJK;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Server → client: the body {@code from} is becoming the body {@code to}, over {@code ticks}. Sent before {@code from} is gone. */
public record TransfigurePayload(int from, int to, Vec3 at, float yaw, int ticks) implements CustomPacketPayload {
    public static final Type<TransfigurePayload> TYPE = new Type<>(JJK.id("transfigure"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TransfigurePayload> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeVarInt(p.from);
        buf.writeVarInt(p.to);
        buf.writeDouble(p.at.x);
        buf.writeDouble(p.at.y);
        buf.writeDouble(p.at.z);
        buf.writeFloat(p.yaw);
        buf.writeVarInt(p.ticks);
    }, buf -> new TransfigurePayload(buf.readVarInt(), buf.readVarInt(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readFloat(), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
