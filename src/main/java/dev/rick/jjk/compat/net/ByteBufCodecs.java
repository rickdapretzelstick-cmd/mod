package dev.rick.jjk.compat.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** The codecs the mod uses. */
public final class ByteBufCodecs {
    private ByteBufCodecs() {}

    public static final StreamCodec<FriendlyByteBuf, Boolean> BOOL = StreamCodec.of(FriendlyByteBuf::writeBoolean, FriendlyByteBuf::readBoolean);
    public static final StreamCodec<FriendlyByteBuf, Integer> VAR_INT = StreamCodec.of(FriendlyByteBuf::writeVarInt, FriendlyByteBuf::readVarInt);
    /** Stands in for dev.rick.jjk.compat.net.ByteBufCodecs.ITEM_LIST (1.20.5+). */
    public static final StreamCodec<FriendlyByteBuf, List<ItemStack>> ITEM_LIST =
            StreamCodec.of((b, l) -> b.writeCollection(l, FriendlyByteBuf::writeItem), b -> b.readList(FriendlyByteBuf::readItem));
}
