package dev.rick.jjk.compat.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;

/** 1.20.1 has no registry-aware buffer: a plain FriendlyByteBuf (items carry their NBT on it). */
public class RegistryFriendlyByteBuf extends FriendlyByteBuf {
    public RegistryFriendlyByteBuf(ByteBuf source) {
        super(source);
    }

    public static RegistryFriendlyByteBuf wrap(FriendlyByteBuf buf) {
        return buf instanceof RegistryFriendlyByteBuf r ? r : new RegistryFriendlyByteBuf(buf);
    }
}
