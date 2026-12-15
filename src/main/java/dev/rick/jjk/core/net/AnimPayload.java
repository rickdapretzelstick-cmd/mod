package dev.rick.jjk.core.net;

import dev.rick.jjk.JJK;
import dev.rick.jjk.compat.net.RegistryFriendlyByteBuf;
import dev.rick.jjk.compat.net.StreamCodec;
import dev.rick.jjk.compat.net.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Server → client: start a pose animation on an entity ("" stops the current one). */
public record AnimPayload(int entityId, String anim, float speed) implements CustomPacketPayload {
    public static final Type<AnimPayload> TYPE = new Type<>(JJK.id("anim"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AnimPayload> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeVarInt(p.entityId); buf.writeUtf(p.anim); buf.writeFloat(p.speed);
    }, buf -> new AnimPayload(buf.readVarInt(), buf.readUtf(), buf.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
