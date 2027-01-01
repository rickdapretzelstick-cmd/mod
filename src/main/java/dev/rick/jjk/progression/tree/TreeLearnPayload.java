package dev.rick.jjk.progression.tree;

import dev.rick.jjk.JJK;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client → server: the player held down a button on {@code kit}'s tree. The server decides whether it is learned. ("": start over, in Creative.) */
public record TreeLearnPayload(String kit, String node) implements CustomPacketPayload {
    public static final Type<TreeLearnPayload> TYPE = new Type<>(JJK.id("tree_learn"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TreeLearnPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeUtf(p.kit, 64);
                buf.writeUtf(p.node, 64);
            }, buf -> new TreeLearnPayload(buf.readUtf(64), buf.readUtf(64)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
